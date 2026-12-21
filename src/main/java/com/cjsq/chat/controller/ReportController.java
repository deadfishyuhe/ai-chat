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
import com.cjsq.chat.service.ReportService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.30 获取右侧历史测评列表。
 * <p>
 * list.do：无参数，返回 data.list（reportId、title、submitTime、labelList）。
 */
@RestController
@RequestMapping("/app/report")
public class ReportController {

    @Autowired
    private ReportService reportService;

    /**
     * 3.30 获取历史测评列表（按提交时间倒序）
     *
     * @return data.list 每项 reportId、title、submitTime、labelList
     */
    @PostMapping("/list.do")
    public Result list(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(reportService.getReportList(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 测评详情。info.reqId(R)
     *
     * @return data.meta、answerRecords、overallSummary、dimensionAnalysis
     */
    @PostMapping("/detail.do")
    public Result detail(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Object reqIdObj = json.get("reportId");
        Integer reqId = reqIdObj instanceof Number ? ((Number) reqIdObj).intValue() : null;
        try {
            return ResultUtil.success(reportService.getReportDetail(userInfo.getUid(), reqId));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
}
