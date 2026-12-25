package com.contest.commission.config;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 当前登录用户上下文与简单 Token 会话管理 */
public final class AuthContext {

    public static final String ROLE_BRANCH = "BRANCH";
    public static final String ROLE_CITY_ADMIN = "CITY_ADMIN";
    public static final String ROLE_SYS_ADMIN = "SYS_ADMIN";

    private static final ThreadLocal<User> CURRENT = new ThreadLocal<>();
    private static final Map<String, User> TOKENS = new ConcurrentHashMap<>();

    private AuthContext() {}

    public static final class User {
        public final long id;
        public final String username;
        public final String displayName;
        public final String role;
        public final String orgName;

        public User(long id, String username, String displayName, String role, String orgName) {
            this.id = id;
            this.username = username;
            this.displayName = displayName;
            this.role = role;
            this.orgName = orgName;
        }
    }

    public static String issue(User user) {
        String token = UUID.randomUUID().toString().replace("-", "");
        TOKENS.put(token, user);
        return token;
    }

    public static User get(String token) {
        return token == null ? null : TOKENS.get(token);
    }

    public static void remove(String token) {
        if (token != null) TOKENS.remove(token);
    }

    public static void set(User user) {
        CURRENT.set(user);
    }

    public static User current() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }

    public static boolean isBranch() {
        return current() != null && ROLE_BRANCH.equals(current().role);
    }

    public static boolean isCityAdmin() {
        return current() != null && ROLE_CITY_ADMIN.equals(current().role);
    }

    public static boolean isSysAdmin() {
        return current() != null && ROLE_SYS_ADMIN.equals(current().role);
    }
}
