package com.cjsq.chat.util;

import java.util.Enumeration;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 解析 HTTP Header {@code xLoginToken}（登录成功返回的 loginToken）。
 */
public final class LoginTokenHeaderResolver {

    private static final String NORMALIZED_NAME = "xlogintoken";

    private static final String[] HEADER_CANDIDATES = {
            "xLoginToken",
            "XLoginToken",
            "xlogintoken",
    };

    private LoginTokenHeaderResolver() {
    }

    public static String resolve(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        for (String name : HEADER_CANDIDATES) {
            String value = trimToNull(request.getHeader(name));
            if (value != null) {
                return value;
            }
        }
        Enumeration<String> names = request.getHeaderNames();
        if (names == null) {
            return null;
        }
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (!isLoginTokenHeaderName(name)) {
                continue;
            }
            String value = trimToNull(request.getHeader(name));
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    static boolean isLoginTokenHeaderName(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        return NORMALIZED_NAME.equals(normalizeHeaderName(name));
    }

    private static String normalizeHeaderName(String name) {
        return name.trim().toLowerCase();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
