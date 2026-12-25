package com.contest.commission.controller;

import com.contest.commission.common.ApiResult;
import com.contest.commission.config.AuthContext;
import com.contest.commission.service.AuthService;
import com.contest.commission.service.CommissionService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/** 系统管理员接口：规则版本配置、阶梯维护、用户与权限、操作日志 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final JdbcTemplate jdbc;
    private final AuthService authService;
    private final CommissionService commissionService;

    public AdminController(JdbcTemplate jdbc, AuthService authService, CommissionService commissionService) {
        this.jdbc = jdbc;
        this.authService = authService;
        this.commissionService = commissionService;
    }

    @GetMapping("/rules")
    public Map<String, Object> rules() {
        List<Map<String, Object>> rules = jdbc.queryForList("SELECT * FROM rule_version ORDER BY id DESC");
        for (Map<String, Object> r : rules) {
            r.put("ladders", jdbc.queryForList(
                "SELECT * FROM rule_ladder WHERE rule_id = ? ORDER BY lower_bound", r.get("id")));
        }
        return ApiResult.ok(rules);
    }

    /** 新增规则版本与阶梯；新增后重算即生效，无需改代码 */
    @PostMapping("/rules")
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> createRule(@RequestBody Map<String, Object> body) {
        String name = str(body.get("versionName"));
        String from = str(body.get("effectiveFrom"));
        String to = str(body.get("effectiveTo"));
        String mode = str(body.getOrDefault("calcMode", "EXCESS"));
        if (name.isEmpty() || !from.matches("\\d{4}-(0[1-9]|1[0-2])")
                || !to.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new IllegalArgumentException("规则名称与生效期间(yyyy-MM)不能为空且格式须正确");
        }
        if (!List.of("EXCESS", "FULL").contains(mode)) {
            throw new IllegalArgumentException("计提模式只能是 EXCESS 或 FULL");
        }
        jdbc.update(
            "INSERT INTO rule_version(version_name, effective_from, effective_to, calc_mode, cap_amount, "
            + "floor_amount, veto_rate, enabled, remark) VALUES (?,?,?,?,?,?,?,?,?)",
            name, from, to, mode, dec(body.get("capAmount")), dec(body.get("floorAmount")),
            dec(body.get("vetoRate")), 1, str(body.get("remark")));
        long ruleId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        List<Map<String, Object>> ladders = (List<Map<String, Object>>) body.get("ladders");
        if (ladders == null || ladders.isEmpty()) {
            throw new IllegalArgumentException("至少配置一条阶梯");
        }
        int i = 0;
        for (Map<String, Object> l : ladders) {
            jdbc.update(
                "INSERT INTO rule_ladder(rule_id, lower_bound, upper_bound, rate, sort_no) VALUES (?,?,?,?,?)",
                ruleId, dec(l.get("lowerBound")), dec(l.get("upperBound")),
                dec(l.get("rate")), ++i);
        }
        authService.log(AuthContext.current().username, "CREATE_RULE", name,
                "生效 " + from + " ~ " + to + "，阶梯 " + ladders.size() + " 档", "SUCCESS");
        return ApiResult.ok(Map.of("ruleId", ruleId), "规则版本已创建，点击重算即生效");
    }

    @PostMapping("/rules/{id}/toggle")
    public Map<String, Object> toggleRule(@PathVariable long id) {
        jdbc.update("UPDATE rule_version SET enabled = 1 - enabled WHERE id = ?", id);
        authService.log(AuthContext.current().username, "TOGGLE_RULE", String.valueOf(id), "切换启用状态", "SUCCESS");
        return ApiResult.ok(null, "规则状态已更新");
    }

    @GetMapping("/users")
    public Map<String, Object> users() {
        return ApiResult.ok(authService.listUsers());
    }

    @PostMapping("/users")
    public Map<String, Object> createUser(@RequestBody Map<String, String> body) {
        authService.createUser(body.get("username"), body.get("displayName"), body.get("password"),
                body.get("role"), body.get("orgName"));
        return ApiResult.ok(null, "用户已创建");
    }

    @GetMapping("/logs")
    public Map<String, Object> logs() {
        return ApiResult.ok(commissionService.logs());
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private java.math.BigDecimal dec(Object o) {
        return o == null || String.valueOf(o).isBlank()
                ? java.math.BigDecimal.ZERO : new java.math.BigDecimal(String.valueOf(o).trim());
    }
}
