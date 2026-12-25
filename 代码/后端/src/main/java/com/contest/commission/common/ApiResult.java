package com.contest.commission.common;

import java.util.LinkedHashMap;
import java.util.Map;

/** 统一接口返回结构 */
public class ApiResult {
    private final int code;
    private final String message;
    private final Object data;

    private ApiResult(int code, String message, Object data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static Map<String, Object> ok(Object data) {
        return of(0, "ok", data);
    }

    public static Map<String, Object> ok(Object data, String message) {
        return of(0, message, data);
    }

    public static Map<String, Object> fail(String message) {
        return of(1, message, null);
    }

    public static Map<String, Object> fail(int code, String message) {
        return of(code, message, null);
    }

    private static Map<String, Object> of(int code, String message, Object data) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("message", message);
        m.put("data", data);
        return m;
    }
}
