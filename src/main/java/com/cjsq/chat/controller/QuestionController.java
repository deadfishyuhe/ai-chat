package com.cjsq.chat.controller;

import java.util.ArrayList;
import java.util.List;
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
import com.cjsq.chat.service.QuestionService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.28 获取题库列表；3.29 提交做题结果。
 * <p>
 * list.do：无参数，返回 data.list（题目列表，含 questionId、title、options）。
 * submitanswers.do：info 内 list(R) 答案列表，每项 questionId、optionId；返回 data.reqId。
 */
@RestController
@RequestMapping("/app/question")
public class QuestionController {

    @Autowired
    private QuestionService questionService;

    /**
     * 3.28 获取题库列表
     *
     * @return data.list 每项 questionId、title、options（optionId、optionText）
     */
    @PostMapping("/list.do")
    public Result list(HttpServletRequest request, Map<String, Object> map, String info) {
        try {
            return ResultUtil.success(questionService.getQuestionList());
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.29 提交做题结果（一次全部提交）
     *
     * @return data.reqId 本次做题 id
     */
    @PostMapping("/submitanswers.do")
    public Result submitAnswers(HttpServletRequest request, Map<String, Object> map, String info) {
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
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Object listObj = json.get("list");
        List<Map<String, Object>> list = new ArrayList<>();
        if (listObj instanceof List) {
            for (Object o : (List<?>) listObj) {
                if (o instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> item = (Map<String, Object>) o;
                    list.add(item);
                }
            }
        }
        try {
            return ResultUtil.success(questionService.submitAnswers(userInfo.getUid(), list));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.31 同步结果
     *
     * @param info reqId(R) 本次做题 id，flag(R) 0 不同步 1 同步
     */
    @PostMapping("/syncAnswers.do")
    public Result syncAnswers(HttpServletRequest request, Map<String, Object> map, String info) {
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
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Object reqIdObj = json.get("reqId");
        Object flagObj = json.get("flag");
        Integer reqId = reqIdObj instanceof Number ? ((Number) reqIdObj).intValue() : null;
        Integer flag = flagObj instanceof Number ? ((Number) flagObj).intValue() : null;
        try {
            questionService.syncAnswers(userInfo.getUid(), reqId, flag);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
}
