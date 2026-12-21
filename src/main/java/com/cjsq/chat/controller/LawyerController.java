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
import com.cjsq.chat.service.LawyerService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 律师/律所 C 端接口。
 */
@RestController
@RequestMapping("/app/lawyer")
public class LawyerController {

    @Autowired
    private LawyerService lawyerService;

    /**
     * 3.98 找律师列表。支持游客；info：searchText(C)、tagId(C，-1/空/0 表示全部)、pageSize(O)、pageNum(O)、date(C 第 1 页不传)。
     */
    @PostMapping("/searchList.do")
    public Result searchList(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String searchText = MapUtils.getString(json, "searchText");
        Integer tagId = MapUtils.getInteger(json, "tagId");
        Integer pageSize = MapUtils.getInteger(json, "pageSize", 10);
        Integer pageNum = MapUtils.getInteger(json, "pageNum", 1);
        java.util.Date date = null;
        String dateStr = MapUtils.getString(json, "date");
        if (dateStr != null && !dateStr.isEmpty()) {
            try {
                date = java.sql.Timestamp.valueOf(dateStr.replace("T", " "));
            } catch (Exception ignored) {
            }
        }
        try {
            return ResultUtil.success(lawyerService.searchLawyerList(searchText, tagId, pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.99 找机构列表。支持游客；info：searchText(C)、pageSize(O)、pageNum(O)、date(C 第 1 页不传)。
     */
    @PostMapping("/firmList.do")
    public Result firmList(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String searchText = MapUtils.getString(json, "searchText");
        Integer pageSize = MapUtils.getInteger(json, "pageSize", 10);
        Integer pageNum = MapUtils.getInteger(json, "pageNum", 1);
        java.util.Date date = null;
        String dateStr = MapUtils.getString(json, "date");
        if (dateStr != null && !dateStr.isEmpty()) {
            try {
                date = java.sql.Timestamp.valueOf(dateStr.replace("T", " "));
            } catch (Exception ignored) {
            }
        }
        try {
            return ResultUtil.success(lawyerService.searchFirmList(searchText, pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.100 律所机构详情。支持游客；info：firmId(R)。data.info 为资料对象。
     */
    @PostMapping("/firmDetail.do")
    public Result firmDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer firmId = MapUtils.getInteger(json, "firmId");
        try {
            return ResultUtil.success(lawyerService.getFirmDetail(firmId));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.101 律所旗下律师列表。支持游客；info：firmId(R)、pageSize(O)、pageNum(O)、date(C 第 1 页不传)。
     */
    @PostMapping("/firmAgentList.do")
    public Result firmAgentList(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer firmId = MapUtils.getInteger(json, "firmId");
        Integer pageSize = MapUtils.getInteger(json, "pageSize", 10);
        Integer pageNum = MapUtils.getInteger(json, "pageNum", 1);
        java.util.Date date = null;
        String dateStr = MapUtils.getString(json, "date");
        if (dateStr != null && !dateStr.isEmpty()) {
            try {
                date = java.sql.Timestamp.valueOf(dateStr.replace("T", " "));
            } catch (Exception ignored) {
            }
        }
        try {
            return ResultUtil.success(lawyerService.listFirmAgents(firmId, pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.102 律所选择列表（保存专家资料）。须登录；info：searchText(C)、pageSize(O)、pageNum(O)、date(C 第 1 页不传)。
     */
    @PostMapping("/firmSelectList.do")
    public Result firmSelectList(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String searchText = MapUtils.getString(json, "searchText");
        Integer pageSize = MapUtils.getInteger(json, "pageSize", 10);
        Integer pageNum = MapUtils.getInteger(json, "pageNum", 1);
        java.util.Date date = null;
        String dateStr = MapUtils.getString(json, "date");
        if (dateStr != null && !dateStr.isEmpty()) {
            try {
                date = java.sql.Timestamp.valueOf(dateStr.replace("T", " "));
            } catch (Exception ignored) {
            }
        }
        try {
            return ResultUtil.success(lawyerService.selectFirmList(searchText, pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.103 律师角色列表（保存专家资料）。须登录；info 无参；全量不分页。
     */
    @PostMapping("/roleList.do")
    public Result roleList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(lawyerService.listRoles());
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }
}
