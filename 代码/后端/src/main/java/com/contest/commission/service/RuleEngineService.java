package com.contest.commission.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 规则配置化计提引擎：
 * 按期间查找生效规则版本 → 按阶梯（超额累进/全额比例）计算 → 应用否决项、保底、封顶。
 * 修改规则版本后点击「重算」即生效，无需改动任何代码。
 */
@Service
public class RuleEngineService {

    private final JdbcTemplate jdbc;

    public RuleEngineService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> findRule(String period) {
        List<Map<String, Object>> rules = jdbc.queryForList(
            "SELECT * FROM rule_version WHERE enabled = 1 AND effective_from <= ? AND effective_to >= ? "
            + "ORDER BY effective_from DESC, id DESC LIMIT 1", period, period);
        if (rules.isEmpty()) {
            throw new IllegalStateException("期间 " + period + " 没有生效的规则版本，请先在「规则配置」中维护");
        }
        Map<String, Object> rule = rules.get(0);
        List<Map<String, Object>> ladders = jdbc.queryForList(
            "SELECT * FROM rule_ladder WHERE rule_id = ? ORDER BY lower_bound, sort_no", rule.get("id"));
        rule.put("ladders", ladders);
        return rule;
    }

    /** 计算单个单位的计提结果 */
    public Map<String, Object> calculate(String period, String orgName, BigDecimal target, BigDecimal actual) {
        if (target == null || target.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("目标值必须大于 0（" + orgName + "）");
        }
        if (actual == null) {
            throw new IllegalArgumentException("完成值不能为空（" + orgName + "）");
        }
        Map<String, Object> rule = findRule(period);
        long ruleId = ((Number) rule.get("id")).longValue();
        String mode = String.valueOf(rule.getOrDefault("calc_mode", "EXCESS"));
        BigDecimal cap = dec(rule.get("cap_amount"));
        BigDecimal floor = dec(rule.get("floor_amount"));
        BigDecimal vetoRate = dec(rule.get("veto_rate"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> ladders = (List<Map<String, Object>>) rule.get("ladders");

        BigDecimal achieveRate = actual.divide(target, 6, RoundingMode.HALF_UP);
        // 计提基数 = 完成值（万元）× 10000 元
        BigDecimal baseAmount = actual.multiply(new BigDecimal("10000")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal raw = BigDecimal.ZERO;
        String flag = "NORMAL";

        // 否决项优先：达成率低于阈值直接归零
        if (vetoRate.compareTo(BigDecimal.ZERO) > 0 && achieveRate.compareTo(vetoRate) < 0) {
            raw = BigDecimal.ZERO;
            flag = "VETO";
        } else {
            if ("FULL".equalsIgnoreCase(mode)) {
                // 全额比例：按完成值命中阶梯取单一比例
                for (Map<String, Object> l : ladders) {
                    BigDecimal lo = dec(l.get("lower_bound")), hi = dec(l.get("upper_bound"));
                    if (actual.compareTo(lo) >= 0 && actual.compareTo(hi) < 0) {
                        raw = baseAmount.multiply(dec(l.get("rate"))).setScale(2, RoundingMode.HALF_UP);
                        break;
                    }
                }
            } else {
                // 超额累进：按区间逐段计提
                for (Map<String, Object> l : ladders) {
                    BigDecimal lo = dec(l.get("lower_bound")), hi = dec(l.get("upper_bound"));
                    if (actual.compareTo(lo) <= 0) break;
                    BigDecimal part = actual.min(hi).subtract(lo);
                    if (part.compareTo(BigDecimal.ZERO) > 0) {
                        raw = raw.add(part.multiply(new BigDecimal("10000"))
                                .multiply(dec(l.get("rate"))));
                    }
                }
                raw = raw.setScale(2, RoundingMode.HALF_UP);
            }
        }

        BigDecimal finalAmount = raw;
        if ("VETO".equals(flag)) {
            // 否决项不触发保底
        } else if (cap.compareTo(BigDecimal.ZERO) > 0 && finalAmount.compareTo(cap) > 0) {
            finalAmount = cap;
            flag = "CAP";
        } else if (floor.compareTo(BigDecimal.ZERO) > 0 && finalAmount.compareTo(floor) < 0) {
            finalAmount = floor;
            flag = "FLOOR";
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("period", period);
        out.put("org_name", orgName);
        out.put("target_value", target);
        out.put("actual_value", actual);
        out.put("achieve_rate", achieveRate);
        out.put("base_amount", baseAmount);
        out.put("raw_commission", raw);
        out.put("final_commission", finalAmount);
        out.put("adjust_flag", flag);
        out.put("rule_id", ruleId);
        out.put("rule_version", String.valueOf(rule.get("version_name")));
        return out;
    }

    private BigDecimal dec(Object v) {
        if (v == null) return BigDecimal.ZERO;
        return new BigDecimal(String.valueOf(v));
    }
}
