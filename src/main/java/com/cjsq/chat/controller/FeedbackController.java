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
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.FeedbackService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 用户反馈：文字 + 逗号分隔图片 URL。
 */
@RestController
@RequestMapping("/app/feedback")
public class FeedbackController {

    private static final Logger log = LoggerFactory.getLogger(FeedbackController.class);

    @Autowired
    private FeedbackService feedbackService;

    /**
     * 提交反馈。
     * info: content（C）、imgUrls（C，逗号拼接最多 6 张）；二者不能同时为空。
     * uid / client_flag / 设备信息从 auth（UserInfo）获取。
     */
    @RequestMapping("/submit.do")
    public Result submit(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(StringUtil.isBlank(info) ? "{}" : info);
        } catch (Exception e) {
            log.warn("[feedback/submit] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String content = MapUtils.getString(json, "content");
        String imgUrls = MapUtils.getString(json, "imgUrls");

        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }

        try {
            Long feedbackId = feedbackService.submit(content, imgUrls, userInfo);
            Map<String, Object> data = new HashMap<>(2);
            data.put("feedbackId", feedbackId);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }
}
