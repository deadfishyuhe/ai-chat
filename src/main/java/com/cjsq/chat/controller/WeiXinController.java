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
import com.cjsq.chat.dto.WxAuthResultDTO;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ExpertSvcPayService;
import com.cjsq.chat.service.UserService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 微信授权；切片 3：微信 APP/小程序下单与测试支付（不做 H5）。
 */
@RestController
@RequestMapping("/app/wx")
public class WeiXinController {

    private static final Logger log = LoggerFactory.getLogger(WeiXinController.class);

    @Autowired
    private UserService userService;
    @Autowired
    private ExpertSvcPayService expertSvcPayService;

    /**
     * 3.90 获取微信网页授权用户信息。
     * info: code（R）
     * 返回 data.bean：openid / unionid / nickname / phone（空表示未绑定）
     */
    @RequestMapping("/getAuthUser.do")
    public Result getAuthUser(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info);
        } catch (Exception e) {
            log.warn("[wx getAuthUser] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String code = StringUtil.trimToEmpty(MapUtils.getString(json, "code"));
        if (StringUtil.isEmpty(code)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "code为空");
        }
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请求上下文异常");
        }
        String clientFlag = StringUtil.trimToEmpty(MapUtils.getString(json, "clientFlag"));
        if (StringUtil.isEmpty(clientFlag)) {
            clientFlag = StringUtil.trimToEmpty(userInfo.getClientFlag());
        }
        if (!"03".equals(clientFlag) && !"04".equals(clientFlag)) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "仅支持App微信授权");
        }
        String platCode = userInfo.getPlatCode();
        try {
            WxAuthResultDTO bean = userService.getWxAuthInfo(code, clientFlag, platCode);
            Map<String, Object> ret = new HashMap<>(2);
            ret.put("bean", bean);
            return ResultUtil.success(ret);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.96 获取微信小程序授权用户信息（是否已绑定手机号）。
     * info: code（R，wx.login）
     * 返回 data.flag：1 已绑定，0 未绑定。
     * 注意：本接口会消费 code，回传 App 登录前须重新 wx.login。
     */
    @RequestMapping("/getMiniAuthUser.do")
    public Result getMiniAuthUser(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info);
        } catch (Exception e) {
            log.warn("[wx getMiniAuthUser] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String code = StringUtil.trimToEmpty(MapUtils.getString(json, "code"));
        if (StringUtil.isEmpty(code)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "code为空");
        }
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请求上下文异常");
        }
        String platCode = userInfo.getPlatCode();
        try {
            int flag = userService.getMiniPhoneBindFlag(code, platCode);
            Map<String, Object> ret = new HashMap<>(2);
            ret.put("flag", flag);
            return ResultUtil.success(ret);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.52 微信支付下单。微信 APP 与小程序共用；H5 本期不支持。
     * 小程序（client_flag=05）info 上送 code（wx.login），后端换 openid，不上送 openid。
     */
    @RequestMapping("/pay.do")
    public Result pay(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcPayService.wxPay(userInfo, json));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.51 测试支付。模拟支付成功并进入待接单。
     */
    @RequestMapping("/testPay.do")
    public Result testPay(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcPayService.testPay(userInfo.getUid(), MapUtils.getString(json, "payOrderNum"));
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    private static UserInfo currentUser(HttpServletRequest request, Map<String, Object> map) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        return userInfo;
    }
}
