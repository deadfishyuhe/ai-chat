package com.cjsq.chat.filter;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.config.UnifiedApiProperties;
import com.cjsq.chat.constant.UserConfig;
import com.cjsq.chat.dto.VersionCheckResDTO;
import com.cjsq.chat.logging.SlowApiLogger;
import com.cjsq.chat.message.SseChatResponse;
import com.cjsq.chat.message.UnifiedResponse;
import com.cjsq.chat.message.UnifiedResponseSignUtil;
import com.cjsq.chat.service.LoginTokenValidator;
import com.cjsq.chat.service.LoginTokenValidator.ValidationResult;
import com.cjsq.chat.service.VersionCheckService;
import com.cjsq.chat.service.impl.VersionCheckServiceImpl;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.FrontSeqGenerator;
import com.cjsq.chat.util.LoginTokenHeaderResolver;
import com.cjsq.chat.util.RequestUriUtils;
import com.cjsq.chat.utils.LoadSysProperties;
import com.cjsq.chat.utils.LoadUserConfigProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 非 SSE 接口统一请求处理（1.4 通信报文规范）
 * 校验 referer（仅 {@code REFERER_CHECK_APIS} 白名单接口校验）、App 强制升级（{@code VERSION_FORCE_UPDATE_PASS_APIS}）、
 * timestamp、info、auth、sign；auth 设备字段写入 {@link UserInfo}
 */
public class UnifiedRequestFilter extends OncePerRequestFilter {

    private static final String PARAM_TIMESTAMP = "timestamp";
    private static final String PARAM_INFO = "info";
    private static final String PARAM_AUTH = "auth";
    private static final String PARAM_SIGN = "sign";
    private static final String HEADER_REFERER = "referer";
    /** 登录成功返回的 loginToken，新 App 业务请求通过 Header xLoginToken 携带 */
    /** sys_user_config.item_key：referer 校验原文，与请求头 referer 比较 MD5 后值（不区分大小写） */
    private static final String CONFIG_HD_TMP = "hdTmp";
    private static final String ERROR_APP_VERSION_EMPTY = "100026";
    private static final String ERROR_FORCE_UPDATE = "E10027";
    private static final String SYS_PROP_DEFAULT_PLAT_CODE = "defaultPlatCode";

    private static final int MAX_LEN_TIMESTAMP = 13;
    private static final int MAX_LEN_INFO_DEFAULT = 3000;
    private static final int MAX_LEN_INFO_5000 = 5000;
    private static final int MAX_LEN_INFO_30000 = 30000;
    private static final int MAX_LEN_INFO_50000 = 50000;
    private static final int MAX_LEN_INFO_100000 = 100000;
    private static final int MAX_LEN_AUTH = 1000;
    private static final int MAX_LEN_SIGN = 400;
    private static final int MAX_LEN_AUTH_DEVICE_FIELD = 60;
    private static final int MAX_LEN_CLIENT_FLAG = 2;
    /** info 在配置 maxLen 基础上允许上浮 20%（如 1000 配置 → 实际拦截阈值 1200） */
    private static final double INFO_LENGTH_TOLERANCE_RATIO = 0.2d;
    private static final Set<String> VALID_CLIENT_FLAGS = Set.of("01", "02", "03", "04", "05");
    /** 兼容线上未传 client_flag，默认 wap(H5) */
    private static final String DEFAULT_CLIENT_FLAG = "02";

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
    private final VersionCheckService versionCheckService;
    private final MultipartResolver multipartResolver;
    private final LoginTokenValidator loginTokenValidator;

    public UnifiedRequestFilter(ObjectMapper objectMapper, UnifiedApiProperties unifiedApiProperties,
                                VersionCheckService versionCheckService,
                                MultipartResolver multipartResolver,
                                LoginTokenValidator loginTokenValidator) {
        this.objectMapper = objectMapper;
        this.unifiedApiProperties = unifiedApiProperties;
        this.versionCheckService = versionCheckService;
        this.multipartResolver = multipartResolver;
        this.loginTokenValidator = loginTokenValidator;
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

        String uriPath = RequestUriUtils.pathWithoutContext(request);
        boolean isSseStream = isAppChatSendDo(uriPath);
        ContentCachingResponseWrapper responseWrapper = isSseStream ? null : new ContentCachingResponseWrapper(response);
        HttpServletResponse responseToUse = isSseStream ? response : responseWrapper;

        long startTime = System.currentTimeMillis();
        String frontSeq = FrontSeqGenerator.generateFrontSeq(unifiedApiProperties.getLogId());
        String ip = getIpAddress(request);
        request.setAttribute("ip", ip);
        MDC.put("frontSeq", frontSeq);
        MDC.put("ip", ip);
        MDC.put("apiName", uriPath);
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
                log.warn("[统一请求] multipart 解析失败 uri={}", uriPath, e);
                writeErrorResponse(response, uriPath, "100031", "multipart 解析失败");
                return;
            }
        }

        try {
            if (!validateReferer(requestToUse, uriPath, response)) {
                return;
            }

            String timestamp = requestToUse.getParameter(PARAM_TIMESTAMP);
            String info = requestToUse.getParameter(PARAM_INFO);
            String auth = requestToUse.getParameter(PARAM_AUTH);
            String sign = requestToUse.getParameter(PARAM_SIGN);
            int effectiveInfoMaxLen = resolveInfoMaxLen(uriPath);
            int effectiveInfoHardLimit = maxLenWithTolerance(effectiveInfoMaxLen);

            // 先输出请求参数日志（含 multipart 如 /app/dataset/uploadFiles.do），便于排查
            if (log.isInfoEnabled()) {
                log.info("[统一请求] uri={} timestamp={} infoLen={} infoMaxLen={} infoHardLimit={} authLen={} signLen={} info={} auth={}",
                        uriPath,
                        timestamp == null ? "null" : timestamp,
                        normalizedCharLength(info),
                        effectiveInfoMaxLen,
                        effectiveInfoHardLimit,
                        auth == null ? 0 : auth.length(),
                        sign == null ? 0 : sign.length(),
                        info == null ? "null" : truncate(info, LOG_INFO_MAX_LEN),
                        auth == null ? "null" : truncate(auth, LOG_AUTH_MAX_LEN));
            }

            if (timestamp == null || timestamp.isBlank()) {
                log.error("[统一请求] uri={} errorCode=100001 msg=缺少参数: timestamp", uriPath);
                writeErrorResponse(response, uriPath, "100001", "缺少参数: timestamp");
                return;
            }
            if (info == null || info.isBlank()) {
                log.error("[统一请求] uri={} errorCode=100002 msg=缺少参数: info", uriPath);
                writeErrorResponse(response, uriPath, "100002", "缺少参数: info");
                return;
            }
            if (auth == null || auth.isBlank()) {
                log.error("[统一请求] uri={} errorCode=100003 msg=缺少参数: auth", uriPath);
                writeErrorResponse(response, uriPath, "100003", "缺少参数: auth");
                return;
            }
            if (sign == null || sign.isBlank()) {
                log.error("[统一请求] uri={} errorCode=100004 msg=缺少参数: sign", uriPath);
                writeErrorResponse(response, uriPath, "100004", "缺少参数: sign");
                return;
            }

            if (timestamp.length() > MAX_LEN_TIMESTAMP) {
                log.error("[统一请求] uri={} errorCode=100011 msg=timestamp 长度超过 13", uriPath);
                writeErrorResponse(response, uriPath, "100011", "timestamp 长度超过 13");
                return;
            }
            if (normalizedCharLength(info) > effectiveInfoHardLimit) {
                log.error("[统一请求] uri={} errorCode=100012 msg=info 长度超过 {} rawLen={} normalizedLen={} hardLimit={}",
                        uriPath, effectiveInfoMaxLen, info.length(), normalizedCharLength(info), effectiveInfoHardLimit);
                writeErrorResponse(response, uriPath, "100012", "内容长度超过 " + effectiveInfoMaxLen);
                return;
            }
            if (auth.length() > MAX_LEN_AUTH) {
                log.error("[统一请求] uri={} errorCode=100013 msg=auth 长度超过 1000", uriPath);
                writeErrorResponse(response, uriPath, "100013", "auth 长度超过 1000");
                return;
            }
            if (sign.length() > MAX_LEN_SIGN) {
                log.error("[统一请求] uri={} errorCode=100014 msg=sign 长度超过 400", uriPath);
                writeErrorResponse(response, uriPath, "100014", "sign 长度超过 400");
                return;
            }

            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> infoMap = objectMapper.readValue(info, Map.class);
                requestToUse.setAttribute(ATTR_PARSED_INFO, infoMap);
            } catch (Exception e) {
                log.error("[统一请求] uri={} errorCode=100021 msg=info 非合法 JSON", uriPath, e);
                writeErrorResponse(response, uriPath, "100021", "info 非合法 JSON 字符串");
                return;
            }

            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> authMap = objectMapper.readValue(auth, Map.class);
                requestToUse.setAttribute(ATTR_PARSED_AUTH, authMap);
                UserInfo userInfo = new UserInfo();
                userInfo.setIp((String) requestToUse.getAttribute("ip"));
                if (userInfo.getIp() == null) {
                    userInfo.setIp(getIpAddress(requestToUse));
                }
                if (!validateAndFillUserInfoFromAuth(authMap, userInfo, uriPath, response)) {
                    return;
                }
                if (!validateAppVersion(uriPath, userInfo, response)) {
                    return;
                }
                if (!validateLoginTokenHeader(request, uriPath, userInfo, response)) {
                    return;
                }
                requestToUse.setAttribute(ATTR_USER, userInfo);
            } catch (Exception e) {
                log.error("[统一请求] uri={} errorCode=100022 msg=auth 非合法 JSON", uriPath, e);
                writeErrorResponse(response, uriPath, "100022", "auth 非合法 JSON 字符串");
                return;
            }

            log.debug("[统一请求] uri={} 校验通过", uriPath);
            filterChain.doFilter(requestToUse, responseToUse);

            if (responseWrapper != null) {
                // SSE 流式接口不包装，避免 ContentCachingResponseWrapper 缓冲导致前端收不到流
                byte[] content = responseWrapper.getContentAsByteArray();
                responseWrapper.copyBodyToResponse();
                if (log.isInfoEnabled()) {
                    try {
                        if (content != null && content.length > 0) {
                            String body = new String(content, StandardCharsets.UTF_8);
                            log.info("[统一请求] uri={} responseBody={}", uriPath, truncate(body, LOG_RESPONSE_MAX_LEN));
                        } else {
                            log.info("[统一请求] uri={} responseBody=(empty len={})", uriPath, content == null ? 0 : content.length);
                        }
                    } catch (Exception e) {
                        log.warn("[统一请求] uri={} 响应日志输出异常", uriPath, e);
                    }
                }
            }
        } finally {
            if (multipartResolved && requestToUse instanceof MultipartHttpServletRequest) {
                try {
                    multipartResolver.cleanupMultipart((MultipartHttpServletRequest) requestToUse);
                } catch (Exception e) {
                    log.error("[统一请求] multipart cleanup 异常 uri={}", uriPath, e);
                }
            }
            long reqTime = System.currentTimeMillis() - startTime;
            log.info("===> request-end-time= {} ms", reqTime);
            long slowLimit = unifiedApiProperties.getSlowApiTimeLimit();
            if (slowLimit > 0 && reqTime > slowLimit) {
                SlowApiLogger.log(frontSeq, uriPath, uriPath, reqTime);
            }
            MDC.remove("frontSeq");
            MDC.remove("ip");
            MDC.remove("apiName");
            MDC.remove("phone");
        }
    }

    /**
     * 解析 auth 设备/客户端字段到 {@link UserInfo}；client_flag 未传时默认 {@value #DEFAULT_CLIENT_FLAG}（wap/H5）。
     */
    private boolean validateAndFillUserInfoFromAuth(Map<String, Object> authMap, UserInfo userInfo, String uriPath,
            HttpServletResponse response) throws IOException {
        userInfo.setUid(MapUtils.getInteger(authMap, "uid"));

        String imeiErr = validateOptionalAuthFieldLength(authMap, "imei", MAX_LEN_AUTH_DEVICE_FIELD);
        if (imeiErr != null) {
            writeAuthFieldError(response, uriPath, imeiErr);
            return false;
        }
        userInfo.setImei(trimToNull(MapUtils.getString(authMap, "imei")));

        String osErr = validateOptionalAuthFieldLength(authMap, "os", MAX_LEN_AUTH_DEVICE_FIELD);
        if (osErr != null) {
            writeAuthFieldError(response, uriPath, osErr);
            return false;
        }
        userInfo.setOs(trimToNull(MapUtils.getString(authMap, "os")));

        String osVersionErr = validateOptionalAuthFieldLength(authMap, "os_version", MAX_LEN_AUTH_DEVICE_FIELD);
        if (osVersionErr != null) {
            writeAuthFieldError(response, uriPath, osVersionErr);
            return false;
        }
        userInfo.setOsVersion(trimToNull(MapUtils.getString(authMap, "os_version")));

        String deviceTypeErr = validateOptionalAuthFieldLength(authMap, "devicetype", MAX_LEN_AUTH_DEVICE_FIELD);
        if (deviceTypeErr != null) {
            writeAuthFieldError(response, uriPath, deviceTypeErr);
            return false;
        }
        userInfo.setDevicetype(trimToNull(MapUtils.getString(authMap, "devicetype")));

        String appVersionErr = validateOptionalAuthFieldLength(authMap, "app_version", MAX_LEN_AUTH_DEVICE_FIELD);
        if (appVersionErr != null) {
            writeAuthFieldError(response, uriPath, appVersionErr);
            return false;
        }
        userInfo.setAppVersion(trimToNull(MapUtils.getString(authMap, "app_version")));

        String clientFlag = trimToNull(MapUtils.getString(authMap, "client_flag"));
        if (clientFlag == null) {
            clientFlag = DEFAULT_CLIENT_FLAG;
            log.debug("[统一请求] uri={} client_flag 未传，使用默认值 {}", uriPath, DEFAULT_CLIENT_FLAG);
        }
        if (clientFlag.length() > MAX_LEN_CLIENT_FLAG) {
            log.error("[统一请求] uri={} errorCode=100025 msg=client_flag 长度超过 {}", uriPath, MAX_LEN_CLIENT_FLAG);
            writeErrorResponse(response, uriPath, "100025", "client_flag 长度超过 " + MAX_LEN_CLIENT_FLAG);
            return false;
        }
        if (!VALID_CLIENT_FLAGS.contains(clientFlag)) {
            log.error("[统一请求] uri={} errorCode=100024 msg=client_flag 无效 value={}", uriPath, clientFlag);
            writeErrorResponse(response, uriPath, "100024", "client_flag 无效");
            return false;
        }
        userInfo.setClientFlag(clientFlag);

        String platCode = LoadSysProperties.get(SYS_PROP_DEFAULT_PLAT_CODE);
        userInfo.setPlatCode(platCode != null ? platCode.trim() : null);

        if (VersionCheckServiceImpl.isAppClient(clientFlag) && StringUtil.isEmpty(userInfo.getAppVersion())) {
            log.error("[统一请求] uri={} errorCode={} msg=缺少参数: app_version", uriPath, ERROR_APP_VERSION_EMPTY);
            writeErrorResponse(response, uriPath, ERROR_APP_VERSION_EMPTY, "缺少参数: app_version");
            return false;
        }
        return true;
    }

    /**
     * xLoginToken 非空时校验会话；排除列表内接口、header 为空、未启用时跳过。
     * 失败统一 errorCode=E30005，msg 区分过期/被顶号/无效。
     */
    private boolean validateLoginTokenHeader(HttpServletRequest request, String uriPath, UserInfo userInfo,
            HttpServletResponse response) throws IOException {
        if (!isLoginTokenCheckEnabled()) {
            return true;
        }
        if (RequestUriUtils.isUriInApiList(uriPath, UserConfig.LOGIN_TOKEN_CHECK_PASS_APIS)) {
            return true;
        }
        String headerToken = LoginTokenHeaderResolver.resolve(request);
        if (headerToken == null) {
            if (log.isDebugEnabled() && userInfo != null && userInfo.getUid() != null
                    && VersionCheckServiceImpl.isAppClient(userInfo.getClientFlag())) {
                log.debug("[统一请求][loginToken] uri={} uid={} 未解析到 xLoginToken Header",
                        uriPath, userInfo.getUid());
            }
            return true;
        }
        if (log.isDebugEnabled()) {
            log.debug("[统一请求][loginToken] uri={} uid={} tokenPrefix={}",
                    uriPath, userInfo != null ? userInfo.getUid() : null, truncate(headerToken, 12));
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return true;
        }
        ValidationResult result = loginTokenValidator.validateForFilter(userInfo.getUid(), headerToken);
        if (!result.isValid()) {
            log.warn("[统一请求][loginToken] uri={} uid={} errorCode={} msg={}",
                    uriPath, userInfo.getUid(), ExceptionConst.USER_IS_LOGIN_OTHER, result.getMessage());
            writeErrorResponse(response, uriPath, ExceptionConst.USER_IS_LOGIN_OTHER, result.getMessage());
            return false;
        }
        userInfo.setLoginToken(headerToken);
        return true;
    }

    private static boolean isLoginTokenCheckEnabled() {
        String enabled = UserConfig.LOGIN_TOKEN_CHECK_ENABLED;
        if (enabled == null || enabled.isBlank()) {
            return true;
        }
        return !"false".equalsIgnoreCase(enabled.trim()) && !"0".equals(enabled.trim());
    }

    /**
     * App（03/04）强制升级：版本低于库内且 update_type=1 且未命中 filter 时拦截，白名单接口除外。
     */
    private boolean validateAppVersion(String uriPath, UserInfo userInfo, HttpServletResponse response)
            throws IOException {
        if (userInfo == null || !VersionCheckServiceImpl.isAppClient(userInfo.getClientFlag())) {
            return true;
        }
        if (isUriInVersionPassList(uriPath)) {
            log.debug("[统一请求][version] uri={} 在 VERSION_FORCE_UPDATE_PASS_APIS 白名单，跳过强制升级拦截", uriPath);
            return true;
        }
        boolean force;
        try {
            force = versionCheckService.needForceUpdate(userInfo);
        } catch (Exception e) {
            log.warn("[统一请求][version] uri={} 版本检查异常，放行 msg={}", uriPath, e.getMessage());
            return true;
        }
        if (!force) {
            log.debug("[统一请求][version] uri={} platCode={} appVersion={} 无需强制升级",
                    uriPath, userInfo.getPlatCode(), userInfo.getAppVersion());
            return true;
        }
        VersionCheckResDTO upgradeInfo = versionCheckService.checkVersion(userInfo);
        log.error("[统一请求][version] uri={} errorCode={} platCode={} clientFlag={} appVersion={} latest={}",
                uriPath, ERROR_FORCE_UPDATE, userInfo.getPlatCode(), userInfo.getClientFlag(),
                userInfo.getAppVersion(), upgradeInfo != null ? upgradeInfo.getNum() : null);
        writeErrorResponse(response, uriPath, ERROR_FORCE_UPDATE, "该版本已下线请升级至最新版本", "");
        return false;
    }

    private static boolean isUriInVersionPassList(String uriPath) {
        return RequestUriUtils.isUriInApiList(uriPath, UserConfig.VERSION_FORCE_UPDATE_PASS_APIS);
    }

    /** 可选 auth 字段：有值时校验最大长度（无缓冲），返回错误文案或 null */
    private static String validateOptionalAuthFieldLength(Map<String, Object> authMap, String field, int maxLen) {
        String value = trimToNull(MapUtils.getString(authMap, field));
        if (value != null && normalizedCharLength(value) > maxLen) {
            return field + " 长度超过 " + maxLen;
        }
        return null;
    }

    /** info 配置长度 maxLen 的上浮 20% 后硬限制，如 maxLen=1000 → 1200 */
    private static int maxLenWithTolerance(int maxLen) {
        if (maxLen <= 0) {
            return 0;
        }
        return maxLen + (int) Math.ceil(maxLen * INFO_LENGTH_TOLERANCE_RATIO);
    }

    /**
     * 与前端一致的长度：将 {@code \r\n}、{@code \r} 归一为 {@code \n} 后再计字符数。
     * 避免 Windows/网关把 LF 变为 CRLF 导致服务端 rawLen 偏大（如 32 vs 42）。
     */
    private static int normalizedCharLength(String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        return normalizeLineBreaks(value).length();
    }

    private static String normalizeLineBreaks(String text) {
        if (text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private void writeAuthFieldError(HttpServletResponse response, String uriPath, String msg) throws IOException {
        log.error("[统一请求] uri={} errorCode=100025 msg={}", uriPath, msg);
        writeErrorResponse(response, uriPath, "100025", msg);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * referer 校验：页面 URL 校验 {@link #PROP_REFERER_DOMAININFO} 合法域名；
     * 32 位十六进制则与 sys_user_config.hdTmp 的 MD5 比对（不区分大小写）。
     */
    private boolean validateReferer(HttpServletRequest request, String uriPath, HttpServletResponse response)
            throws IOException {
        String checkApis = UserConfig.REFERER_CHECK_APIS;
        if (checkApis == null || checkApis.isBlank()) {
            log.info("[统一请求][referer] uri={} REFERER_CHECK_APIS 未配置或为空，跳过 referer 校验", uriPath);
            return true;
        }
        if (!isUriInRefererCheckList(uriPath, checkApis)) {
            log.info("[统一请求][referer] uri={} 未命中 REFERER_CHECK_APIS 白名单 configured={}，跳过校验",
                    uriPath, checkApis);
            return true;
        }
        log.info("[统一请求][referer] uri={} 命中白名单，执行 referer 校验 configured={}", uriPath, checkApis);
        String referer = request.getHeader(HEADER_REFERER);
        if (referer == null || referer.isBlank()) {
            log.error("[统一请求][referer] uri={} errorCode=100005 msg=缺少 referer", uriPath);
            writeErrorResponse(response, uriPath, "100005", "缺少 referer");
            return false;
        }
        referer = referer.trim();
        boolean pageUrl = isRefererPageUrl(referer);
        log.info("[统一请求][referer] uri={} 开始校验 mode={} referer={}",
                uriPath, pageUrl ? "domain" : "md5", truncate(referer, LOG_INFO_MAX_LEN));
        if (pageUrl) {
            return validateRefererDomain(referer, uriPath, response);
        }
        return validateRefererMd5(referer, uriPath, response);
    }

    /**
     * 判断 uri 是否在 referer 校验白名单内。
     * 支持完全相等，以及带 Servlet 上下文前缀的路径（如 /cjsqaichat/app/label/list.do 匹配 /app/label/list.do）。
     */
    private static boolean isUriInRefererCheckList(String uriPath, String checkApis) {
        return RequestUriUtils.isUriInApiList(uriPath, checkApis);
    }

    /** 页面 URL：含协议、// 或域名点号；非 32 位 MD5 令牌 */
    private static boolean isRefererPageUrl(String referer) {
        if (isRefererMd5Token(referer)) {
            return false;
        }
        return referer.contains("://") || referer.startsWith("//") || referer.contains(".");
    }

    private static boolean isRefererMd5Token(String referer) {
        return referer != null && referer.matches("^[a-fA-F0-9]{32}$");
    }

    private boolean validateRefererDomain(String referer, String uriPath, HttpServletResponse response)
            throws IOException {
        String domainConfig = UserConfig.REFERER_DOMAININFO;
        if (domainConfig == null || domainConfig.isBlank()) {
            log.error("[统一请求][referer] uri={} errorCode=100005 msg=合法 referer 域名未配置 REFERER_DOMAININFO 为空",
                    uriPath);
            writeErrorResponse(response, uriPath, "100005", "合法 referer 域名未配置");
            return false;
        }
        String host = extractRefererHost(referer);
        if (host == null || host.isBlank()) {
            log.error("[统一请求][referer] uri={} errorCode=100005 msg=referer 域名解析失败 referer={}", uriPath,
                    truncate(referer, LOG_INFO_MAX_LEN));
            writeErrorResponse(response, uriPath, "100005", "referer 域名解析失败");
            return false;
        }
        log.info("[统一请求][referer] uri={} 域名校验 host={} whitelist={}", uriPath, host, domainConfig);
        String hostLower = host.toLowerCase();
        for (String part : domainConfig.split(",")) {
            String allowed = part != null ? part.trim() : "";
            if (allowed.isEmpty()) {
                continue;
            }
            String allowedLower = allowed.toLowerCase();
            if (hostLower.equals(allowedLower) || hostLower.endsWith("." + allowedLower)) {
                log.info("[统一请求][referer] uri={} 域名校验通过 host={} matched={}", uriPath, host, allowed);
                return true;
            }
        }
        log.error("[统一请求][referer] uri={} errorCode=100005 msg=referer 域名不在白名单 host={} whitelist={}",
                uriPath, host, domainConfig);
        writeErrorResponse(response, uriPath, "100005", "referer 域名不在白名单");
        return false;
    }

    private static String extractRefererHost(String referer) {
        try {
            String url = referer.trim();
            if (!url.contains("://")) {
                url = "http://" + (url.startsWith("//") ? url.substring(2) : url);
            }
            URI uri = URI.create(url);
            return uri.getHost();
        } catch (Exception e) {
            return null;
        }
    }

    /** 与 sys_user_config.hdTmp 的 MD5 比对；hdTmp 未配置时跳过 */
    private boolean validateRefererMd5(String referer, String uriPath, HttpServletResponse response)
            throws IOException {
        String hdTmp = LoadUserConfigProperties.get(CONFIG_HD_TMP);
        if (hdTmp == null || hdTmp.isBlank()) {
            log.info("[统一请求][referer] uri={} hdTmp 未配置，跳过 MD5 校验", uriPath);
            return true;
        }
        String expectedMd5 = StringUtil.md5Hex(hdTmp.trim());
        log.info("[统一请求][referer] uri={} MD5 校验 refererLen={} expectedPrefix={}",
                uriPath, referer.length(), truncate(expectedMd5, 8));
        if (!expectedMd5.equalsIgnoreCase(referer)) {
            log.error("[统一请求][referer] uri={} errorCode=100005 msg=referer MD5 校验失败 refererPrefix={} expectedPrefix={}",
                    uriPath, truncate(referer, 8), truncate(expectedMd5, 8));
            writeErrorResponse(response, uriPath, "100005", "referer 校验失败");
            return false;
        }
        log.info("[统一请求][referer] uri={} MD5 校验通过", uriPath);
        return true;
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

    private int resolveInfoMaxLen(String uri) {
    	 if (uri != null && unifiedApiProperties.getInfoLen100000Apis().contains(uri)) {
             return MAX_LEN_INFO_100000;
         }
    	 if (uri != null && unifiedApiProperties.getInfoLen50000Apis().contains(uri)) {
             return MAX_LEN_INFO_50000;
         }
        if (uri != null && unifiedApiProperties.getInfoLen30000Apis().contains(uri)) {
            return MAX_LEN_INFO_30000;
        }
        if (uri != null && unifiedApiProperties.getInfoLen5000Apis().contains(uri)) {
            return MAX_LEN_INFO_5000;
        }
        int configuredDefault = unifiedApiProperties.getDefaultInfoMaxLen();
        return configuredDefault > 0 ? configuredDefault : MAX_LEN_INFO_DEFAULT;
    }

    /**
     * 校验失败：普通接口返回 UnifiedResponse JSON；
     * 聊天 SSE（仅 {@code /app/chat/send.do}）返回与 {@code DifyChatController} 相同的
     * {@code text/event-stream} + {@code event: done} + {@link SseChatResponse} JSON。
     */
    private void writeErrorResponse(HttpServletResponse response, String uriPath, String errorCode, String msg)
            throws IOException {
        writeErrorResponse(response, uriPath, errorCode, msg, null);
    }

    private void writeErrorResponse(HttpServletResponse response, String uriPath, String errorCode, String msg,
            Object data) throws IOException {
        if (isAppChatSendDo(uriPath)) {
            writeChatSseFilterError(response, errorCode, msg);
            return;
        }
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        UnifiedResponse body = buildUnifiedResponse(errorCode, msg, data);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    /**
     * 仅聊天流式接口 {@code /app/chat/send.do}（与 {@link com.cjsq.chat.controller.DifyChatController#stream} 映射一致）。
     */
    private static boolean isAppChatSendDo(String uriPath) {
        return "/app/chat/send.do".equals(uriPath);
    }

    /** 对齐 DifyChatController：{@code SseEmitter.event().name("done").data(JsonUtils.toJson(SseChatResponse.error(...)))} */
    private void writeChatSseFilterError(HttpServletResponse response, String errorCode, String msg) throws IOException {
        if (!response.isCommitted()) {
            response.resetBuffer();
        }
        response.setStatus(200);
        response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE + ";charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate");
        response.setHeader("Connection", "close");
        SseChatResponse err = SseChatResponse.error(errorCode, msg);
        String json = objectMapper.writeValueAsString(err);
        var w = response.getWriter();
        w.write("event: done\r\n");
        w.write("data: ");
        w.write(json);
        w.write("\r\n\r\n");
        w.flush();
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
