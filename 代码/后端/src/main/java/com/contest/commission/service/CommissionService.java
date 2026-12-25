package com.contest.commission.service;

import com.contest.commission.config.AuthContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** 基础数据、目标、完成值、导入批次、计提结果、日志等核心业务 */
@Service
public class CommissionService {

    private final JdbcTemplate jdbc;
    private final RuleEngineService ruleEngine;
    private final AuthService authService;

    public CommissionService(JdbcTemplate jdbc, RuleEngineService ruleEngine, AuthService authService) {
        this.jdbc = jdbc;
        this.ruleEngine = ruleEngine;
        this.authService = authService;
    }

    public List<Map<String, Object>> bases() {
        return jdbc.queryForList("SELECT * FROM base_org ORDER BY org_code");
    }

    public void addBase(String orgCode, String orgName, String managerName) {
        if (orgCode == null || orgCode.isBlank() || orgName == null || orgName.isBlank()) {
            throw new IllegalArgumentException("组织编码和名称不能为空");
        }
        jdbc.update("INSERT INTO base_org(org_code, org_name, manager_name) VALUES (?,?,?)",
                orgCode.trim(), orgName.trim(), managerName);
        authService.log(AuthContext.current().username, "ADD_BASE", orgName, "新增基础数据", "SUCCESS");
    }

    public List<Map<String, Object>> targets(String period, String org) {
        AuthContext.User u = AuthContext.current();
        String where = " WHERE 1=1";
        List<Object> args = new ArrayList<>();
        if (period != null && !period.isBlank()) { where += " AND period = ?"; args.add(period); }
        if (AuthContext.isBranch()) { where += " AND org_name = ?"; args.add(u.orgName); }
        else if (org != null && !org.isBlank()) { where += " AND org_name = ?"; args.add(org); }
        return jdbc.queryForList(
            "SELECT t.*, b.manager_name FROM target_record t LEFT JOIN base_org b ON b.org_name=t.org_name "
            + where + " ORDER BY period DESC, org_name", args.toArray());
    }

    public List<Map<String, Object>> actuals(String period) {
        return jdbc.queryForList(
            "SELECT a.*, b.manager_name FROM actual_record a LEFT JOIN base_org b ON b.org_name=a.org_name "
            + " WHERE (? IS NULL OR ? = '' OR period = ?) ORDER BY period DESC, org_name",
            period, period == null ? "" : period, period);
    }

    public void saveTarget(String period, String org, BigDecimal value) {
        AuthContext.User u = AuthContext.current();
        if (AuthContext.isBranch() && !u.orgName.equals(org)) {
            authService.log(u.username, "SAVE_TARGET_DENIED", org, "越权录入其他单位目标", "DENIED");
            throw new SecurityException("越权：只能录入本单位(" + u.orgName + ")的目标");
        }
        if (!AuthContext.isBranch() && !AuthContext.isSysAdmin()) {
            throw new SecurityException("越权：仅分公司用户或系统管理员可录入目标");
        }
        checkTargetValue(value);
        upsertTarget(period, org, value, u.username, null);
        recalculate(period);
        authService.log(u.username, "SAVE_TARGET", org, "期间 " + period + " 目标 " + value, "SUCCESS");
    }

    public void saveActual(String period, String org, BigDecimal value) {
        if (!AuthContext.isCityAdmin() && !AuthContext.isSysAdmin()) {
            authService.log(AuthContext.current().username, "SAVE_ACTUAL_DENIED", org, "非市公司管理员导入完成值", "DENIED");
            throw new SecurityException("越权：仅市公司管理员可录入完成值");
        }
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("完成值不能为空或为负");
        }
        upsertActual(period, org, value, AuthContext.current().username, null);
        recalculate(period);
        authService.log(AuthContext.current().username, "SAVE_ACTUAL", org, "期间 " + period + " 完成值 " + value, "SUCCESS");
    }

    /** 确认导入预览：批量入库 + 批次记录 + 自动触发测算 */
    @Transactional
    public Map<String, Object> confirmImport(String importType, String fileName, String defaultPeriod,
                                             List<Map<String, Object>> rows) {
        AuthContext.User u = AuthContext.current();
        if ("TARGET".equalsIgnoreCase(importType)) {
            if (AuthContext.isCityAdmin()) {
                throw new SecurityException("越权：目标由分公司用户录入，市公司管理员统一导入完成值");
            }
        } else if ("ACTUAL".equalsIgnoreCase(importType)) {
            if (!AuthContext.isCityAdmin() && !AuthContext.isSysAdmin()) {
                authService.log(u.username, "IMPORT_DENIED", fileName, "分公司用户尝试导入完成值", "DENIED");
                throw new SecurityException("越权：仅市公司管理员可导入完成值");
            }
        } else {
            throw new IllegalArgumentException("导入类型只能是 TARGET 或 ACTUAL");
        }
        if (rows == null || rows.isEmpty()) {
            throw new IllegalArgumentException("没有可导入的数据行");
        }
        String batchNo = "B" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
        jdbc.update(
            "INSERT INTO import_batch(batch_no, import_type, period, operator, org_name, file_name, row_count) "
            + "VALUES (?,?,?,?,?,?,?)",
            batchNo, importType.toUpperCase(), defaultPeriod, u.username, u.orgName, fileName, rows.size());
        long batchId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        int ok = 0, fail = 0;
        Set<String> periods = new HashSet<>();
        for (Map<String, Object> row : rows) {
            @SuppressWarnings("unchecked")
            List<String> errors = (List<String>) row.get("errors");
            String org = str(row.get("orgName"));
            String period = str(row.get("period"));
            Object val = row.get("value");
            if (errors != null && !errors.isEmpty()) {
                fail++;
                continue;
            }
            // 服务端二次校验，防止绕过前端预览
            if (org.isEmpty() || period == null || period.isBlank() || val == null) {
                fail++;
                continue;
            }
            BigDecimal value = new BigDecimal(String.valueOf(val));
            if ("TARGET".equalsIgnoreCase(importType)) {
                if (AuthContext.isBranch() && !u.orgName.equals(org)) {
                    fail++;
                    continue;
                }
                if (value.compareTo(BigDecimal.ZERO) <= 0) { fail++; continue; }
                upsertTarget(period, org, value, u.username, batchId);
            } else {
                if (value.compareTo(BigDecimal.ZERO) < 0) { fail++; continue; }
                upsertActual(period, org, value, u.username, batchId);
            }
            periods.add(period);
            ok++;
        }
        jdbc.update("UPDATE import_batch SET success_count=?, fail_count=?, status=? WHERE id=?",
                ok, fail, fail == 0 ? "SUCCESS" : "PARTIAL", batchId);
        // 上传后自动触发测算（规则配置化，重算即生效）
        int recalculated = 0;
        for (String p : periods) {
            recalculated += recalculate(p);
        }
        authService.log(u.username, "IMPORT_" + importType.toUpperCase(), fileName,
                "成功 " + ok + " 行，失败 " + fail + " 行，自动重算 " + recalculated + " 条", "SUCCESS");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("batchNo", batchNo);
        out.put("batchId", batchId);
        out.put("successCount", ok);
        out.put("failCount", fail);
        out.put("recalculated", recalculated);
        out.put("periods", periods);
        return out;
    }

    private void upsertTarget(String period, String org, BigDecimal value, String operator, Long batchId) {
        jdbc.update(
            "INSERT INTO target_record(period, org_name, target_value, batch_id, operator) VALUES (?,?,?,?,?) "
            + "ON DUPLICATE KEY UPDATE target_value=VALUES(target_value), batch_id=VALUES(batch_id), operator=VALUES(operator)",
            period, org, value, batchId, operator);
    }

    private void upsertActual(String period, String org, BigDecimal value, String operator, Long batchId) {
        jdbc.update(
            "INSERT INTO actual_record(period, org_name, actual_value, batch_id, operator) VALUES (?,?,?,?,?) "
            + "ON DUPLICATE KEY UPDATE actual_value=VALUES(actual_value), batch_id=VALUES(batch_id), operator=VALUES(operator)",
            period, org, value, batchId, operator);
    }

    /** 按期间重算计提结果，返回重算条数 */
    public int recalculate(String period) {
        List<Map<String, Object>> targets = jdbc.queryForList(
            "SELECT org_name, target_value FROM target_record WHERE period = ?", period);
        List<Map<String, Object>> actuals = jdbc.queryForList(
            "SELECT org_name, actual_value FROM actual_record WHERE period = ?", period);
        Map<String, BigDecimal> tMap = new LinkedHashMap<>(), aMap = new LinkedHashMap<>();
        for (Map<String, Object> r : targets) tMap.put(str(r.get("org_name")), new BigDecimal(String.valueOf(r.get("target_value"))));
        for (Map<String, Object> r : actuals) aMap.put(str(r.get("org_name")), new BigDecimal(String.valueOf(r.get("actual_value"))));
        Set<String> orgs = new LinkedHashSet<>();
        orgs.addAll(tMap.keySet());
        orgs.addAll(aMap.keySet());
        int done = 0;
        for (String org : orgs) {
            BigDecimal t = tMap.get(org), a = aMap.get(org);
            if (t == null || a == null) continue; // 目标或完成值缺失，不生成结果
            Map<String, Object> c = ruleEngine.calculate(period, org, t, a);
            jdbc.update(
                "INSERT INTO commission_result(period, org_name, target_value, actual_value, achieve_rate, "
                + "base_amount, raw_commission, final_commission, adjust_flag, rule_id, rule_version) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE "
                + "target_value=VALUES(target_value), actual_value=VALUES(actual_value), achieve_rate=VALUES(achieve_rate), "
                + "base_amount=VALUES(base_amount), raw_commission=VALUES(raw_commission), "
                + "final_commission=VALUES(final_commission), adjust_flag=VALUES(adjust_flag), "
                + "rule_id=VALUES(rule_id), rule_version=VALUES(rule_version), calc_time=NOW()",
                period, org, c.get("target_value"), c.get("actual_value"), c.get("achieve_rate"),
                c.get("base_amount"), c.get("raw_commission"), c.get("final_commission"),
                c.get("adjust_flag"), c.get("rule_id"), c.get("rule_version"));
            done++;
        }
        return done;
    }

    public List<Map<String, Object>> results(String period, String org) {
        AuthContext.User u = AuthContext.current();
        String where = " WHERE 1=1";
        List<Object> args = new ArrayList<>();
        if (period != null && !period.isBlank()) { where += " AND period = ?"; args.add(period); }
        if (AuthContext.isBranch()) { where += " AND org_name = ?"; args.add(u.orgName); }
        else if (org != null && !org.isBlank()) { where += " AND org_name = ?"; args.add(org); }
        return jdbc.queryForList("SELECT * FROM commission_result" + where + " ORDER BY period DESC, org_name", args.toArray());
    }

    public List<Map<String, Object>> batches() {
        String where = AuthContext.isBranch() ? " WHERE org_name = ? OR operator = ?" : "";
        Object[] args = AuthContext.isBranch()
                ? new Object[]{AuthContext.current().orgName, AuthContext.current().username} : new Object[0];
        return jdbc.queryForList("SELECT * FROM import_batch" + where + " ORDER BY id DESC LIMIT 50", args);
    }

    public List<Map<String, Object>> logs() {
        return jdbc.queryForList("SELECT * FROM operation_log ORDER BY id DESC LIMIT 100");
    }

    private void checkTargetValue(BigDecimal v) {
        if (v == null || v.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("目标值必须大于 0");
        }
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
