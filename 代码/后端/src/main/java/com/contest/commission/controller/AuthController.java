package com.contest.commission.controller;

import com.contest.commission.common.ApiResult;
import com.contest.commission.config.AuthContext;
import com.contest.commission.service.AuthService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 登录与会话接口 */
@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return ApiResult.ok("commission-system is running");
    }

    @PostMapping("/auth/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body) {
        return ApiResult.ok(authService.login(body.get("username"), body.get("password")), "登录成功");
    }

    @PostMapping("/auth/logout")
    public Map<String, Object> logout(@RequestHeader(value = "X-Token", required = false) String token) {
        AuthContext.remove(token);
        return ApiResult.ok(null, "已退出");
    }

    @GetMapping("/auth/me")
    public Map<String, Object> me() {
        AuthContext.User u = AuthContext.current();
        return ApiResult.ok(Map.of(
            "username", u.username, "displayName", u.displayName,
            "role", u.role, "orgName", u.orgName == null ? "" : u.orgName));
    }
}
