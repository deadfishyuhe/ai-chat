package com.cjsq.chat.controller;

import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ShareInfoService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.4 获取分享内容信息
 * URL: /app/index/getShareInfo.do
 */
@RestController
@RequestMapping("/app/index")
public class IndexController {

    private static final Logger log = LoggerFactory.getLogger(IndexController.class);

    @Autowired
    private ShareInfoService shareInfoService;

    /**
     * 3.4 获取分享内容。info：type(R)、paramId(O, type=0 为 agentId)、shareLink(O, 仅 type=0 可原样回传)。
     * type=-1/1 的 shareLink 由 sys_user_props 配置；type=0 且 App 未传 shareLink 时走 agent 链接模板。
     * 另返回 xcxPage（小程序页）、xcxShareImg（小程序分享图），供 App 分享小程序使用；type=1 原有字段逻辑不变。
     */
    @RequestMapping("/getShareInfo.do")
    public Result getShareInfo(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        String clientFlag = userInfo != null ? userInfo.getClientFlag() : null;
        try {
            log.info("[首页] getShareInfo.do type={} clientFlag={}", json.get("type"), clientFlag);
            return ResultUtil.success(shareInfoService.getShareInfo(json, clientFlag));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }
}
