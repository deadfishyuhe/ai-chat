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
import com.cjsq.chat.service.AgentService;
import com.cjsq.chat.service.GrowthFeedService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.16 获取首页专家资料。
 */
@RestController
@RequestMapping("/app/homepage")
public class HomepageController {

    @Autowired
    private AgentService agentService;
    @Autowired

    private GrowthFeedService growthFeedService;

    /**
     * 3.16 获取首页专家资料。无参数，uid 从登录态获取。
     */
    @PostMapping("/agentDetail.do")
    public Result agentDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(agentService.getHomepageAgentDetail(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.17 获取首页大脑训练工具列表。无参数，uid 从登录态获取。
     */
    @PostMapping("/tools.do")
    public Result tools(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(agentService.getHomepageBrainTools(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    /**

     * 3.18 获取首页成长动态（最近 5 条）。无业务参数，uid 从登录态获取。

     */

    @PostMapping("/growthList.do")

    public Result growthList(HttpServletRequest request, Map<String, Object> map, String info) {

        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");

       

        if (userInfo == null || userInfo.getUid() == null) {

            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");

        }

        try {

            return ResultUtil.success(growthFeedService.listGrowthFeed(userInfo.getUid()));

        } catch (BizException e) {

            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());

        }

    }



    /**

     * 3.19 获取首页成长动态分页。实现与 {@code DatasetController#conversationList} 一致。

     * <p>

     * 参数（info JSON）：pageSize(O) 默认 10，pageNum(O) 默认 1，date(O) yyyy-MM-dd HH:mm:ss 分页时传。

     *

     * @return data.list；data.date 分页用

     */

    @PostMapping("/growthPageList.do")

    public Result growthPageList(HttpServletRequest request, Map<String, Object> map, String info) {

        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");

       

        if (userInfo == null || userInfo.getUid() == null) {

            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");

        }

        Map<String, Object> json;

        try {

            json = JSONUtils.json2Map(info != null ? info : "{}");

        } catch (Exception e) {

            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");

        }

        Map<String, Object> param = new HashMap<>(6);

        param.put("uid", userInfo.getUid());

        param.put("pageSize", MapUtils.getInteger(json, "pageSize", 10));

        param.put("pageNum", MapUtils.getInteger(json, "pageNum", 1));

        String dateStr = MapUtils.getString(json, "date");

        if (dateStr != null && !dateStr.isEmpty()) {

            try {

                param.put("date", java.sql.Timestamp.valueOf(dateStr.replace("T", " ")));

            } catch (Exception ignored) {

            }

        }

        try {

            Map<String, Object> data = growthFeedService.getGrowthFeedPageList(param);

            return ResultUtil.success(data);

        } catch (BizException e) {

            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());

        }

    }
}
