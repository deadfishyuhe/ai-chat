package com.cjsq.chat.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 请求 URI 规范化：去掉 Servlet 上下文路径（如 /cjsqaichat），得到与 Controller 映射、yml 配置一致的 /app/... 路径。
 */
public final class RequestUriUtils {

    private RequestUriUtils() {
    }

    public static String pathWithoutContext(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return "/";
        }
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            String path = uri.substring(ctx.length());
            return path.isEmpty() ? "/" : path;
        }
        return uri;
    }

    /**
     * 判断请求是否在逗号分隔的 API 白名单内（配置项一般为 /app/xxx.do）。
     * 先去掉 contextPath，再与配置路径比对。
     */
    public static boolean isUriInApiList(HttpServletRequest request, String commaSeparatedApis) {
        return isUriInApiList(pathWithoutContext(request), commaSeparatedApis);
    }

    /**
     * 判断路径是否在逗号分隔的 API 列表中。
     * {@code uriPath} 须为去掉 context 后的路径（如 /app/user/logout.do），与 {@link #pathWithoutContext} 一致。
     */
    public static boolean isUriInApiList(String uriPath, String commaSeparatedApis) {
        if (uriPath == null || uriPath.isEmpty() || commaSeparatedApis == null || commaSeparatedApis.isBlank()) {
            return false;
        }
        for (String part : commaSeparatedApis.split(",")) {
            String api = part != null ? part.trim() : "";
            if (api.isEmpty()) {
                continue;
            }
            if (uriPath.equals(api)) {
                return true;
            }
            if (uriPath.endsWith(api)) {
                int start = uriPath.length() - api.length();
                if (start == 0 || uriPath.charAt(start - 1) == '/') {
                    return true;
                }
            }
        }
        return false;
    }
}
