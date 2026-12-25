package com.contest.commission.service;

import cn.hutool.crypto.SecureUtil;
import com.contest.commission.config.AuthContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 认证、用户管理与操作审计 */
@Service
public class AuthService {

    private final JdbcTemplate jdbc;

    public AuthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("用户名和密码不能为空");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT id, username, display_name, password_hash, role, org_name, enabled FROM sys_user WHERE username = ?",
            username);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("用户不存在");
        }
        Map<String, Object> r = rows.get(0);
        if (!Integer.valueOf(1).equals(((Number) r.get("enabled")).intValue())) {
            throw new IllegalArgumentException("账号已停用");
        }
        String hash = SecureUtil.sha256(password);
        if (!hash.equalsIgnoreCase(String.valueOf(r.get("password_hash")))) {
            log(username, "UNKNOWN", "LOGIN", "密码错误", "ERROR");
            throw new IllegalArgumentException("密码错误");
        }
        AuthContext.User user = new AuthContext.User(
            ((Number) r.get("id")).longValue(), String.valueOf(r.get("username")),
            String.valueOf(r.get("display_name")), String.valueOf(r.get("role")),
            r.get("org_name") == null ? null : String.valueOf(r.get("org_name")));
        String token = AuthContext.issue(user);
        log(user.username, "LOGIN", "登录", "角色 " + user.role, "SUCCESS");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("username", user.username);
        data.put("displayName", user.displayName);
        data.put("role", user.role);
        data.put("orgName", user.orgName);
        return data;
    }

    public List<Map<String, Object>> listUsers() {
        return jdbc.queryForList(
            "SELECT id, username, display_name, role, org_name, enabled FROM sys_user ORDER BY id");
    }

    public void createUser(String username, String displayName, String password, String role, String orgName) {
        if (username == null || username.isBlank() || password == null || password.isBlank()
                || role == null || !List.of(AuthContext.ROLE_BRANCH, AuthContext.ROLE_CITY_ADMIN,
                        AuthContext.ROLE_SYS_ADMIN).contains(role)) {
            throw new IllegalArgumentException("用户名、密码、角色不能为空且角色须合法");
        }
        if (AuthContext.ROLE_BRANCH.equals(role) && (orgName == null || orgName.isBlank())) {
            throw new IllegalArgumentException("分公司用户必须指定所属分公司");
        }
        jdbc.update(
            "INSERT INTO sys_user(username, display_name, password_hash, role, org_name) VALUES (?,?,?,?,?)",
            username, displayName == null ? username : displayName,
            SecureUtil.sha256(password), role, orgName);
        log(AuthContext.current().username, "CREATE_USER", username, "角色 " + role, "SUCCESS");
    }

    public void log(String operator, String action, String target, String detail, String result) {
        AuthContext.User u = AuthContext.current();
        try {
            jdbc.update(
                "INSERT INTO operation_log(operator, role, action, target, detail, result) VALUES (?,?,?,?,?,?)",
                operator == null ? (u == null ? "anonymous" : u.username) : operator,
                u == null ? "" : u.role, action, target, detail, result);
        } catch (Exception ignored) {
        }
    }
}
