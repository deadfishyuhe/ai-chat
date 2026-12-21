package com.cjsq.chat.controller;

import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ExpertSvcPayService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 专家服务包支付页：获取支付信息、支付方式、查单（切片 3，不做 H5）。
 */
@RestController
@RequestMapping("/app/pay")
public class PayController {

    @Autowired
    private ExpertSvcPayService expertSvcPayService;

    /**
     * 3.49 获取订单支付信息。待支付时确保写入 t_pay_order。
     */
    @PostMapping("/getPayInfo.do")
    public Result getPayInfo(HttpServletRequest request, Map<String, Object> map, String info) {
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
            return ResultUtil.success(expertSvcPayService.getPayInfo(userInfo.getUid(),
                    MapUtils.getString(json, "orderNum")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.50 获取支付方式列表。payChannel：1 APP，2 普通 H5，3 微信 H5，4 微信小程序。
     */
    @PostMapping("/getPayTypeList.do")
    public Result getPayTypeList(HttpServletRequest request, Map<String, Object> map, String info) {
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
            return ResultUtil.success(expertSvcPayService.getPayTypeList(userInfo.getUid(),
                    MapUtils.getString(json, "orderNum"), MapUtils.getInteger(json, "payChannel")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.53 支付成功回调订单查询。立即返回；后台异步查单。
     * payType：1 支付宝APP，2 微信APP，3 微信小程序，4 微信公众号，5 微信H5。
     * 本接口不对前端返回业务错误（登录除外）。
     */
    @PostMapping("/queryOrder.do")
    public Result queryOrder(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.success();
        }
        expertSvcPayService.queryOrder(userInfo, MapUtils.getString(json, "payOrderNum"),
                MapUtils.getString(json, "payType"));
        return ResultUtil.success();
    }

    private static UserInfo currentUser(HttpServletRequest request, Map<String, Object> map) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        return userInfo;
    }

    private static Result toError(BizException e) {
        return ResultUtil.error(
                e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                e.getMessage());
    }
}
