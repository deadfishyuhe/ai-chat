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
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.CrawlTaskService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.14 获取抓取任务状态；3.15 提交抓取任务。
 * <p>
 * status.do：无参数，返回 data.status（0 无任务 / 1 进行中 / 2 成功 / 3 失败）、data.msg（失败时有值）。
 * 映射：数据库 status 0/1 -> 返回 1；数据库 2 -> 返回 2；数据库 3 -> 返回 3。
 * submit.do：info 内 url(R) 网页地址。
 */
@RestController
@RequestMapping("/app/crawl")
public class CrawlController {

    @Autowired
    private CrawlTaskService crawlTaskService;

    /**
     * 3.14 获取抓取任务状态。一个用户同时仅有一条进行中任务。
     *
     * @return data.status 0 无任务 1 进行中 2 成功 3 失败；data.msg 失败时有值
     *         （数据库 status 0/1 -> 1，2 -> 2，3 -> 3）
     */
    @PostMapping("/status.do")
    public Result status(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            Map<String, Object> data = crawlTaskService.getStatus(userInfo.getUid());
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.15 提交抓取任务。
     * <p>
     * 参数（info JSON）：url(R) 网页地址。若已有进行中任务（数据库 status=0/1）则拒绝提交。
     */
    @PostMapping("/submit.do")
    public Result submit(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String url = MapUtils.getString(json, "url");
        try {
            crawlTaskService.submitTask(userInfo.getUid(), url);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.16 获取抓取任务列表：仅返回成功状态且 fileName 非空的任务。
     * <p>
     * 参数（info JSON）：pageSize(O) 默认 10，pageNum(O) 默认 1，date(O) yyyy-MM-dd HH:mm:ss 分页时传。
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
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Map<String, Object> param = new HashMap<>(4);
        param.put("uid", userInfo.getUid());
        param.put("pageSize", MapUtils.getInteger(json, "pageSize", 10));
        param.put("pageNum", MapUtils.getInteger(json, "pageNum", 1));
        String dateStr = MapUtils.getString(json, "date");
        if (!StringUtil.isEmpty(dateStr)) {
            try {
                param.put("date", java.sql.Timestamp.valueOf(dateStr.replace("T", " ")));
            } catch (Exception ignored) {
            }
        }
        try {
            return ResultUtil.success(crawlTaskService.getTaskList(param));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    /**
     * 将抓取成功的文件上传到知识库标签。
     * <p>
     * 参数（info JSON）：taskId(R)、labelId(R)
     */
    @PostMapping("/uploadToDataset.do")
    public Result uploadToDataset(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Long taskId = MapUtils.getLong(json, "id");
        Integer labelId = MapUtils.getInteger(json, "labelId");
        try {
            return ResultUtil.success(crawlTaskService.uploadToDataset(userInfo.getUid(), taskId, labelId));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
}
