package com.cjsq.chat.filter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.cjsq.chat.config.UnifiedApiProperties;
import com.cjsq.chat.logging.SlowApiLogger;
import com.cjsq.chat.message.UnifiedResponse;
import com.cjsq.chat.message.UnifiedResponseSignUtil;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.FrontSeqGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 非 SSE 接口统一请求处理（1.4 通信报文规范）
 * 校验并解析 timestamp、info、auth、sign，将解析后的 info/auth 放入 request 属性供 Controller 使用
 */
public class UnifiedRequestFilterbak extends OncePerRequestFilter {

    private static final String PARAM_TIMESTAMP = "timestamp";
    private static final String PARAM_INFO = "info";
    private static final String PARAM_AUTH = "auth";
    private static final String PARAM_SIGN = "sign";

    private static final int MAX_LEN_TIMESTAMP = 13;
    private static final int MAX_LEN_INFO = 3000;
    private static final int MAX_LEN_AUTH = 1000;
    private static final int MAX_LEN_SIGN = 400;

    /** 日志中 info 最大输出长度，超出截断 */
    private static final int LOG_INFO_MAX_LEN = 500;
    /** 日志中 auth 最大输出长度，超出截断 */
    private static final int LOG_AUTH_MAX_LEN = 200;
    /** 日志中响应 body 最大输出长度，超出截断 */
    private static final int LOG_RESPONSE_MAX_LEN = 2000;

    /** 请求属性：解析后的 info 业务参数（Map） */
    public static final String ATTR_PARSED_INFO = "parsedInfo";
    /** 请求属性：解析后的 auth 公共参数（Map） */
    public static final String ATTR_PARSED_AUTH = "parsedAuth";
    /** 请求属性：当前登录用户（与 Controller map 中 _user 一致，供 ArgumentResolver 等使用） */
    public static final String ATTR_USER = "_user";

    private static final Logger log = LoggerFactory.getLogger(UnifiedRequestFilter.class);

    private final ObjectMapper objectMapper;
    private final UnifiedApiProperties unifiedApiProperties;
    private final MultipartResolver multipartResolver;

    public UnifiedRequestFilterbak(ObjectMapper objectMapper, UnifiedApiProperties unifiedApiProperties,
                                MultipartResolver multipartResolver) {
        this.objectMapper = objectMapper;
        this.unifiedApiProperties = unifiedApiProperties;
        this.multipartResolver = multipartResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return unifiedApiProperties.getExcludePaths().stream()
                .anyMatch(path::contains);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // 必须在读取 getParameter 前设置，否则 Postman 等传入的中文会乱码
        request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);

        long startTime = System.currentTimeMillis();
        String uri = request.getRequestURI();
        String frontSeq = FrontSeqGenerator.generateFrontSeq(unifiedApiProperties.getLogId());
        String ip = getIpAddress(request);
        request.setAttribute("ip", ip);
        MDC.put("frontSeq", frontSeq);
        MDC.put("ip", ip);
        MDC.put("apiName", uri);
        log.info("===> request-begin");

        // 若是 multipart/form-data，先解析以便 getParameter(timestamp/info/auth/sign) 可用，统一走后续校验
        HttpServletRequest requestToUse = request;
        boolean multipartResolved = false;
        String enctype = request.getContentType();
        if (enctype != null && !enctype.isBlank() && enctype.toLowerCase().contains("multipart/form-data")
                && multipartResolver != null) {
            try {
                MultipartHttpServletRequest multipartRequest = multipartResolver.resolveMultipart(request);
                requestToUse = multipartRequest;
                multipartResolved = true;
            } catch (Exception e) {
                log.warn("[统一请求] multipart 解析失败 uri={}", uri, e);
                writeErrorResponse(response, "100031", "multipart 解析失败");
                return;
            }
        }

        try {
            String timestamp = requestToUse.getParameter(PARAM_TIMESTAMP);
            String info = requestToUse.getParameter(PARAM_INFO);
            String auth = requestToUse.getParameter(PARAM_AUTH);
            String sign = requestToUse.getParameter(PARAM_SIGN);

            // 先输出请求参数日志（含 multipart 如 /app/dataset/uploadFiles.do），便于排查
            if (log.isInfoEnabled()) {
                log.info("[统一请求] uri={} timestamp={} infoLen={} authLen={} signLen={} info={} auth={}",
                        uri,
                        timestamp == null ? "null" : timestamp,
                        info == null ? 0 : info.length(),
                        auth == null ? 0 : auth.length(),
                        sign == null ? 0 : sign.length(),
                        info == null ? "null" : truncate(info, LOG_INFO_MAX_LEN),
                        auth == null ? "null" : truncate(auth, LOG_AUTH_MAX_LEN));
            }

            if (timestamp == null || timestamp.isBlank()) {
                log.warn("[统一请求] uri={} errorCode=100001 msg=缺少参数: timestamp", uri);
                writeErrorResponse(response, "100001", "缺少参数: timestamp");
                return;
            }
            if (info == null || info.isBlank()) {
                log.warn("[统一请求] uri={} errorCode=100002 msg=缺少参数: info", uri);
                writeErrorResponse(response, "100002", "缺少参数: info");
                return;
            }
            if (auth == null || auth.isBlank()) {
                log.warn("[统一请求] uri={} errorCode=100003 msg=缺少参数: auth", uri);
                writeErrorResponse(response, "100003", "缺少参数: auth");
                return;
            }
            if (sign == null || sign.isBlank()) {
                log.warn("[统一请求] uri={} errorCode=100004 msg=缺少参数: sign", uri);
                writeErrorResponse(response, "100004", "缺少参数: sign");
                return;
            }

            if (timestamp.length() > MAX_LEN_TIMESTAMP) {
                log.warn("[统一请求] uri={} errorCode=100011 msg=timestamp 长度超过 13", uri);
                writeErrorResponse(response, "100011", "timestamp 长度超过 13");
                return;
            }
            if (info.length() > MAX_LEN_INFO) {
                log.warn("[统一请求] uri={} errorCode=100012 msg=info 长度超过 3000", uri);
                writeErrorResponse(response, "100012", "info 长度超过 3000");
                return;
            }
            if (auth.length() > MAX_LEN_AUTH) {
                log.warn("[统一请求] uri={} errorCode=100013 msg=auth 长度超过 1000", uri);
                writeErrorResponse(response, "100013", "auth 长度超过 1000");
                return;
            }
            if (sign.length() > MAX_LEN_SIGN) {
                log.warn("[统一请求] uri={} errorCode=100014 msg=sign 长度超过 400", uri);
                writeErrorResponse(response, "100014", "sign 长度超过 400");
                return;
            }

            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> infoMap = objectMapper.readValue(info, Map.class);
                requestToUse.setAttribute(ATTR_PARSED_INFO, infoMap);
            } catch (Exception e) {
                log.warn("[统一请求] uri={} errorCode=100021 msg=info 非合法 JSON", uri, e);
                writeErrorResponse(response, "100021", "info 非合法 JSON 字符串");
                return;
            }

            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> authMap = objectMapper.readValue(auth, Map.class);
                requestToUse.setAttribute(ATTR_PARSED_AUTH, authMap);
                UserInfo userInfo = new UserInfo();
                userInfo.setUid(MapUtils.getInteger(authMap, "uid"));
                userInfo.setIp((String) requestToUse.getAttribute("ip"));
                if (userInfo.getIp() == null) {
                    userInfo.setIp(getIpAddress(requestToUse));
                }
                requestToUse.setAttribute(ATTR_USER, userInfo);
            } catch (Exception e) {
                log.warn("[统一请求] uri={} errorCode=100022 msg=auth 非合法 JSON", uri, e);
                writeErrorResponse(response, "100022", "auth 非合法 JSON 字符串");
                return;
            }

            log.debug("[统一请求] uri={} 校验通过", uri);
            filterChain.doFilter(requestToUse, responseWrapper);

            // 必须在 copyBodyToResponse 之前取内容，否则缓冲可能被清空导致取不到
            byte[] content = responseWrapper.getContentAsByteArray();
            responseWrapper.copyBodyToResponse();

            if (log.isInfoEnabled()) {
                try {
                    if (content != null && content.length > 0) {
                        String body = new String(content, StandardCharsets.UTF_8);
                        log.info("[统一请求] uri={} responseBody={}", uri, truncate(body, LOG_RESPONSE_MAX_LEN));
                    } else {
                        log.info("[统一请求] uri={} responseBody=(empty len={})", uri, content == null ? 0 : content.length);
                    }
                } catch (Exception e) {
                    log.warn("[统一请求] uri={} 响应日志输出异常", uri, e);
                }
            }
        } finally {
            if (multipartResolved && requestToUse instanceof MultipartHttpServletRequest) {
                try {
                    multipartResolver.cleanupMultipart((MultipartHttpServletRequest) requestToUse);
                } catch (Exception e) {
                    log.warn("[统一请求] multipart cleanup 异常 uri={}", uri, e);
                }
            }
            long reqTime = System.currentTimeMillis() - startTime;
            log.info("===> request-end-time= {} ms", reqTime);
            long slowLimit = unifiedApiProperties.getSlowApiTimeLimit();
            if (slowLimit > 0 && reqTime > slowLimit) {
                SlowApiLogger.log(frontSeq, uri, uri, reqTime);
            }
            MDC.remove("frontSeq");
            MDC.remove("ip");
            MDC.remove("apiName");
            MDC.remove("phone");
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

    private static String truncate(String s, int maxLen) {
        if (s == null) return "null";
        if (s.length() <= maxLen) return s;
        return s.substring(0, maxLen) + "...(len=" + s.length() + ")";
    }

    private void writeErrorResponse(HttpServletResponse response, String errorCode, String msg) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        UnifiedResponse body = buildUnifiedResponse(errorCode, msg, null);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    private UnifiedResponse buildUnifiedResponse(String errorCode, String msg, Object data) {
        String ts = String.valueOf(System.currentTimeMillis());
        String signValue = buildSign(ts);
        
        UnifiedResponse unifiedResponse=new UnifiedResponse();
        unifiedResponse.setData(data);
        unifiedResponse.setErrorCode(errorCode);
        unifiedResponse.setMsg(msg != null ? msg : "");
        unifiedResponse.setTimestamp(ts);
        unifiedResponse.setSign(signValue);
        return unifiedResponse;
    }

    private String buildSign(String timestamp) {
        return UnifiedResponseSignUtil.sign(timestamp, unifiedApiProperties.getAppKey());
    }
}
