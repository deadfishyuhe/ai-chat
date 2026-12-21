package com.cjsq.chat.controller;

import java.util.HashMap;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.dto.AppleAuthResultDTO;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.UserService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.92 获取 APPLE 授权用户信息。
 */
@RestController
@RequestMapping("/app/apple")
public class AppleController {

    private static final Logger log = LoggerFactory.getLogger(AppleController.class);

    @Autowired
    private UserService userService;

    /**
     * 3.92 获取 APPLE 授权用户信息。
     * info: identityToken（R）
     * 返回 data.bean：appleSub / phone（空表示未绑定）
     */
    @RequestMapping("/getAuthUser.do")
    public Result getAuthUser(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info);
        } catch (Exception e) {
            log.warn("[apple getAuthUser] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String identityToken = StringUtil.trimToEmpty(MapUtils.getString(json, "identityToken"));
        if (StringUtil.isEmpty(identityToken)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "identityToken为空");
        }
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请求上下文异常");
        }
        
        String   clientFlag = StringUtil.trimToEmpty(userInfo.getClientFlag());
        String fullName = StringUtil.trimToEmpty(MapUtils.getString(json, "fullName"));
        try {
            AppleAuthResultDTO bean = userService.getAppleAuthInfo(identityToken, clientFlag, fullName);
            Map<String, Object> ret = new HashMap<>(2);
            ret.put("bean", bean);
            return ResultUtil.success(ret);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }
}
