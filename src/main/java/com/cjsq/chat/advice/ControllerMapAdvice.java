package com.cjsq.chat.advice;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.dao.UserDao;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.constant.UserConfig;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.RequestUriUtils;
import com.cjsq.chat.utils.LoadSysProperties;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * 统一封装：为 Controller 的 map 注入 _user，与 DynamicController 用法一致
 * Controller 内：UserInfo user = (UserInfo) MapParamUtil.getObject(map, "_user");
 */
@ControllerAdvice(basePackages = "com.cjsq.chat.controller")
public class ControllerMapAdvice {

    private static final Logger log = LoggerFactory.getLogger(ControllerMapAdvice.class);
    private static final String DEFAULT_CLIENT_FLAG = "02";
    private static final String SYS_PROP_DEFAULT_PLAT_CODE = "defaultPlatCode";

    @Autowired
    private UserDao userDao;

    @ModelAttribute("_user")
    public UserInfo injectUser(HttpServletRequest request) {
        boolean skipAccountActiveCheck = shouldSkipAccountActiveCheck(request);
        UserInfo fromRequest = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        if (fromRequest != null) {
            if (!skipAccountActiveCheck) {
                assertAccountActive(fromRequest.getUid());
            }
            return fromRequest;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> auth = (Map<String, Object>) request.getAttribute(UnifiedRequestFilter.ATTR_PARSED_AUTH);
        if (auth == null) {
            return null;
        }
        Integer uid = MapUtils.getInteger(auth, "uid");
        if (!skipAccountActiveCheck) {
            assertAccountActive(uid);
        }
        String ip = getIpAddress(request);
        UserInfo userInfo = new UserInfo();
        userInfo.setIp(ip);
        userInfo.setUid(uid);
        fillDeviceFieldsFromAuth(userInfo, auth);
        return userInfo;
    }

    /**
     * 与 {@link UnifiedRequestFilter} 一致：从 auth 解析设备/客户端字段到 UserInfo。
     */
    private static void fillDeviceFieldsFromAuth(UserInfo userInfo, Map<String, Object> auth) {
        if (userInfo == null || auth == null) {
            return;
        }
        userInfo.setImei(trimToNull(MapUtils.getString(auth, "imei")));
        userInfo.setOs(trimToNull(MapUtils.getString(auth, "os")));
        userInfo.setOsVersion(trimToNull(MapUtils.getString(auth, "os_version")));
        userInfo.setDevicetype(trimToNull(MapUtils.getString(auth, "devicetype")));
        userInfo.setAppVersion(trimToNull(MapUtils.getString(auth, "app_version")));
        String clientFlag = trimToNull(MapUtils.getString(auth, "client_flag"));
        userInfo.setClientFlag(clientFlag != null ? clientFlag : DEFAULT_CLIENT_FLAG);
        String platCode = LoadSysProperties.get(SYS_PROP_DEFAULT_PLAT_CODE);
        userInfo.setPlatCode(platCode != null ? platCode.trim() : null);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 命中 {@link UserConfig#ACCOUNT_ACTIVE_PASS_APIS} 配置的接口不校验账号状态。
     */
    private static boolean shouldSkipAccountActiveCheck(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        String uriPath = RequestUriUtils.pathWithoutContext(request);
        boolean skip = RequestUriUtils.isUriInApiList(uriPath, UserConfig.ACCOUNT_ACTIVE_PASS_APIS);
        if (skip) {
            log.debug("[account-active] skip check uri={}", uriPath);
        }
        return skip;
    }

    /**
     * 校验用户未禁用且未处于申请注销状态（t_user.enabled / cancel_flag）。
     */
    private void assertAccountActive(Integer uid) {
        if (uid == null) {
            return;
        }
        Map<String, Object> row = userDao.selectAccountFlagsByUid(uid);
        if (row == null || row.isEmpty()) {
            throw new BizException(ExceptionConst.REFRESH_TOKEN_EXPIRE, "用户不存在或账号异常");
        }
        Integer enabled = MapUtils.getInteger(row, "enabled");
        if (enabled == null || enabled != 1) {
            throw new BizException(ExceptionConst.BIZ_COMMON_ERROR, "账号已禁用");
        }
        Integer cancelFlag = MapUtils.getInteger(row, "cancelFlag");
        if (cancelFlag != null && cancelFlag == 1) {
            throw new BizException(ExceptionConst.BIZ_COMMON_ERROR, "账号已申请注销");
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
