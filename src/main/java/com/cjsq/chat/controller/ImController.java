package com.cjsq.chat.controller;

import java.util.HashMap;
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
import com.cjsq.chat.service.ImMessageReportService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 环信相关用户端接口。
 */
@RestController
@RequestMapping("/app/im")
public class ImController {

    @Autowired
    private ImMessageReportService imMessageReportService;

    /**
     * 2.3 举报环信消息。
     * info：msgId(R)、content(C)、targetImUser(R)、imUser(R)、typeId(C)；typeId 与 content 不能同时为空。
     */
    @PostMapping("/reportMessage.do")
    public Result reportMessage(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String msgId = MapUtils.getString(json, "msgId");
        String content = MapUtils.getString(json, "content");
        String targetImUser = MapUtils.getString(json, "targetImUser");
        String imUser = MapUtils.getString(json, "imUser");
        Integer typeId = MapUtils.getInteger(json, "typeId");
        try {
            Long reportId = imMessageReportService.reportMessage(
                    userInfo.getUid(), msgId, content, targetImUser, imUser, typeId);
            Map<String, Object> data = new HashMap<>(1);
            data.put("reportId", reportId);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }
}
