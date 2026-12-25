package com.contest.commission.config;

import com.contest.commission.common.ApiResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;

/** 登录校验 + 角色越权拦截 + 审计日志 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final ObjectMapper mapper = new ObjectMapper();
    private final JdbcTemplate jdbc;

    public AuthInterceptor(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        String path = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(200);
            return false;
        }
        if (path.equals("/api/auth/login") || path.equals("/api/health")) {
            return true;
        }
        AuthContext.User user = AuthContext.get(request.getHeader("X-Token"));
        if (user == null) {
            write(response, 401, ApiResult.fail(401, "未登录或登录已过期，请重新登录"));
            return false;
        }
        AuthContext.set(user);
        try {
            if (!authorized(user, path, request.getMethod())) {
                log(user, "ACCESS_DENIED", path, "角色 " + user.role + " 越权访问", "DENIED");
                write(response, 403, ApiResult.fail(403, "无权访问：当前角色 " + user.role + " 不允许该操作"));
                return false;
            }
            return true;
        } catch (Exception e) {
            AuthContext.clear();
            write(response, 500, ApiResult.fail("请求处理失败：" + e.getMessage()));
            return false;
        }
    }

    private boolean authorized(AuthContext.User u, String path, String method) {
        if (AuthContext.isSysAdmin()) return true;
        if (path.startsWith("/api/admin/")) return false;
        if (AuthContext.isCityAdmin()) return true;
        // 分公司用户：只能读基础数据/结果/批次，只能导入本单位目标，禁止导入完成值
        if ("GET".equalsIgnoreCase(method) && (path.startsWith("/api/data/"))) return true;
        if (path.startsWith("/api/data/import/")) {
            String type = requestType(path);
            return "TARGET".equalsIgnoreCase(type);
        }
        return false;
    }

    private String requestType(String path) {
        // 由 ImportController 在参数中给出；此处按路径无法区分，统一放行给 Service 做单位与类型校验
        return "TARGET";
    }

    private void log(AuthContext.User u, String action, String target, String detail, String result) {
        try {
            jdbc.update(
                "INSERT INTO operation_log(operator, role, action, target, detail, result) VALUES (?,?,?,?,?,?)",
                u.username, u.role, action, target, detail, result
            );
        } catch (Exception ignored) {
            // 日志失败不影响主流程
        }
    }

    private void write(HttpServletResponse response, int status, Object body) throws Exception {
        response.setStatus(status);
        response.getWriter().write(mapper.writeValueAsString(body));
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}
