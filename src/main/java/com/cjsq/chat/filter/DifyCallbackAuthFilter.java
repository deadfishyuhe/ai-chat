package com.cjsq.chat.filter;

import java.io.IOException;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import com.cjsq.chat.config.UnifiedApiProperties;
import com.cjsq.chat.constant.DifyConfig;
import com.cjsq.chat.util.FrontSeqGenerator;
import com.cjsq.chat.util.RequestUriUtils;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Dify 回调专用拦截器：
 * - 仅拦截 /app/dify/* 路径
 * - 校验请求头 Authorization: Bearer xxx 是否与配置的 WORKFLOW_CALLBACK_TOKEN 一致
 * - 输出所有请求参数到日志，便于排查工作流回调问题
 * 不做 info / auth / sign 等 1.4 规范校验。
 */
public class DifyCallbackAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DifyCallbackAuthFilter.class);

    private final UnifiedApiProperties unifiedApiProperties;

    public DifyCallbackAuthFilter(UnifiedApiProperties unifiedApiProperties) {
        this.unifiedApiProperties = unifiedApiProperties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
        String uriPath = RequestUriUtils.pathWithoutContext(request);
        // 只拦截 /app/dify/ 前缀下的接口（与工程上下文无关）
        return !uriPath.contains("/app/dify/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String uriPath = RequestUriUtils.pathWithoutContext(request);
        String ip = getIpAddress(request);
        String logId = unifiedApiProperties != null ? unifiedApiProperties.getLogId() : "CHAT";
        String frontSeq = FrontSeqGenerator.generateFrontSeq(logId);

        MDC.put("frontSeq", frontSeq);
        MDC.put("ip", ip);
        MDC.put("apiName", uriPath);
        try {
            String authHeader = request.getHeader("Authorization");
            String token = DifyConfig.getWorkflowCallbackToken();

            Map<String, String[]> params = request.getParameterMap();
            String paramLog = params.isEmpty()
                    ? "{}"
                    : params.entrySet().stream()
                            .collect(Collectors.toMap(
                                    Map.Entry::getKey,
                                    e -> String.join(",", e.getValue() != null ? e.getValue() : new String[0])))
                            .toString();

            log.info("[DifyCallbackAuth] uri={} Authorization={} params={}", uriPath, authHeader, paramLog);

            if (token != null && !token.isEmpty()) {
                String expected = "Bearer " + token;
                if (authHeader == null || !authHeader.equals(expected)) {
                    log.warn("[DifyCallbackAuth] invalid bearer token uri={}", uriPath);
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("text/plain;charset=UTF-8");
                    response.getWriter().write("unauthorized");
                    return;
                }
            }

            filterChain.doFilter(request, response);
        } finally {
            MDC.remove("frontSeq");
            MDC.remove("ip");
            MDC.remove("apiName");
        }
    }

    private static String getIpAddress(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            int i = xff.indexOf(',');
            return normalizeLoopback(i > 0 ? xff.substring(0, i).trim() : xff.trim());
        }
        String xri = request.getHeader("X-Real-IP");
        if (xri != null && !xri.isEmpty()) return normalizeLoopback(xri.trim());
        return normalizeLoopback(request.getRemoteAddr());
    }

    /** 本机 IPv6 回环地址统一为 127.0.0.1 */
    private static String normalizeLoopback(String ip) {
        if (ip == null) return "127.0.0.1";
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) return "127.0.0.1";
        return ip;
    }
}

