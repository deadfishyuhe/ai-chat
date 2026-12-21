package com.cjsq.chat.controller;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.dto.ConversationReportTypeItemDTO;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ConversationReportService;
import com.cjsq.chat.service.UserConversationService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.32 会话提纲、3.33 会话资料。
 */
@RestController
@RequestMapping("/app/conversation")
public class ConversationController {

    @Autowired
    private UserConversationService userConversationService;
    @Autowired
    private ConversationReportService conversationReportService;

    /**
     * 3.32 获取会话提纲。info：conversationId(C) 即 t_user_conversations.id。
     *
     * @return data.content 提纲文本，可空
     */
    @PostMapping("/getOutLine.do")
    public Result getOutLine(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        try {
            String content = userConversationService.getConversationOutline(userInfo.getUid(), conversationId);
            Map<String, Object> data = new HashMap<>(1);
            data.put("content", content);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.33 获取会话资料。info：conversationId(C) 即 t_user_conversations.id；从 referencest 解析 results[].document.text，
     * 非空片段按顺序带序号（1. 2. …）并以双换行拼接为 content。
     *
     * @return data.content 拼接文本（每条形如「序号. 正文」，条间双换行）
     */
    @PostMapping("/referencest.do")
    public Result referencest(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        try {
            String content = userConversationService.getConversationReferencesContent(userInfo.getUid(), conversationId);
            Map<String, Object> data = new HashMap<>(1);
            data.put("content", content);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    /**
     * 3.37 会话训练完成。info：conversationId(R)。
     */
    @PostMapping("/finish.do")
    public Result finish(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        try {
            Map<String, Object> data = userConversationService.finishConversation(userInfo.getUid(), conversationId);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    /**
     * 3.50 获取会话模式列表。若传 conversationId，则按该会话 mode_type 回填 checkFlag=1。
     * <p>
     * 参数（info JSON）：conversationId(C)
     */
    @PostMapping("/modeTypeList.do")
    public Result modeTypeList(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String conversationId = MapUtils.getString(json, "conversationId");
        try {
            Map<String, Object> data = new HashMap<>(1);
            data.put("list", userConversationService.getModeTypeList(userInfo.getUid(), conversationId));
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.81 获取会话共享状态。info：conversationId(R) 即 t_user_conversations.id。
     *
     * @return data.status 共享状态 0 初始 1 同意 2 不同意
     */
    @PostMapping("/getOpenStatus.do")
    public Result getOpenStatus(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        try {
            return ResultUtil.success(userConversationService.getOpenStatus(userInfo.getUid(), conversationId));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.89 根据会话 id 获取用户环信账号。info：conversationId(R) 即 t_user_conversations.id。
     *
     * @return data.imUser 会话所属用户环信账号
     */
    @PostMapping("/getImUser.do")
    public Result getImUser(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        try {
            return ResultUtil.success(userConversationService.getImUser(userInfo.getUid(), conversationId));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.82 设置会话共享状态。info：conversationId(R)、status(R) 1 同意 2 不同意。
     */
    @PostMapping("/setOpenStatus.do")
    public Result setOpenStatus(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        Integer status = MapUtils.getInteger(json, "status");
        if (status == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "status 不能为空");
        }
        try {
            userConversationService.setOpenStatus(userInfo.getUid(), conversationId, status);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.85 保存专家批注。info：conversationId(R)、msgId(R，后缀 _1 问题/_2 回答)、answer(R)。
     */
    @PostMapping("/realPersonAnswer.do")
    public Result realPersonAnswer(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String conversationId = MapUtils.getString(json, "conversationId");
        String msgId = MapUtils.getString(json, "msgId");
        String answer = MapUtils.getString(json, "answer");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        if (StringUtil.isEmpty(msgId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "msgId 不能为空");
        }
        if (StringUtil.isEmpty(answer)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "answer 不能为空");
        }
        try {
            userConversationService.saveRealPersonAnswer(userInfo.getUid(), conversationId, msgId, answer);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.87 批注完成通知用户。info：conversationId(R)。
     */
    @PostMapping("/notifyAnswerFinish.do")
    public Result notifyAnswerFinish(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        try {
            userConversationService.notifyAnswerFinish(userInfo.getUid(), conversationId);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.86 获取会话批注信息列表（只读；msgId 为 Dify 原始 id，不带 _1/_2 后缀）。
     * info：conversationId(R)、pageSize(O)、pageNum(O)、date(O) 翻页锚点。
     * @return data.list、data.agentName、data.agentLogo、data.pageNum、data.date、data.totalRecord（首页）
     */
    @PostMapping("/getRealPersonAnswerList.do")
    public Result getRealPersonAnswerList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String conversationId = MapUtils.getString(json, "conversationId");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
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
            return ResultUtil.success(userConversationService.getRealPersonAnswerList(
                    userInfo.getUid(), conversationId, pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.83 消息获取数字分身最近对话。info：agentName(C)、pageSize(O)、pageNum(O)、date(O) 翻页锚点。
     */
    @PostMapping("/msgRecentList.do")
    public Result msgRecentList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Map<String, Object> param = new HashMap<>(8);
        param.put("uid", userInfo.getUid());
        param.put("agentName", MapUtils.getString(json, "agentName"));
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
            return ResultUtil.success(userConversationService.getMsgRecentConversationList(param));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.36 首页最近对话列表（不含与自己专家的会话）。info：pageSize(O)、pageNum(O)、date(O) 翻页锚点。
     * 未登录（auth 无 uid）允许调用，返回空列表。
     */
    @PostMapping("/recentList.do")
    public Result recentList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer pageSize = MapUtils.getInteger(json, "pageSize", 10);
        Integer pageNum = MapUtils.getInteger(json, "pageNum", 1);
        if (pageSize == null || pageSize <= 0) {
            pageSize = 10;
        }
        if (pageNum == null || pageNum <= 0) {
            pageNum = 1;
        }
        if (userInfo == null) {
            Map<String, Object> empty = new HashMap<>(4);
            empty.put("list", Collections.emptyList());
            empty.put("pageNum", pageNum);
            empty.put("date", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
            if (pageNum == 1) {
                empty.put("totalRecord", 0);
            }
            return ResultUtil.success(empty);
        }
        Map<String, Object> param = new HashMap<>(6);
        param.put("uid", userInfo.getUid());
        param.put("pageSize", pageSize);
        param.put("pageNum", pageNum);
        String dateStr = MapUtils.getString(json, "date");
        if (dateStr != null && !dateStr.isEmpty()) {
            try {
                param.put("date", java.sql.Timestamp.valueOf(dateStr.replace("T", " ")));
            } catch (Exception ignored) {
            }
        }
        try {
            return ResultUtil.success(userConversationService.getRecentConversationList(param));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.37 置顶会话。info：agentId(R)。
     */
    @PostMapping("/setTop.do")
    public Result setTop(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer agentId = MapUtils.getInteger(json, "agentId");
        try {
            userConversationService.setConversationTop(userInfo.getUid(), agentId);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.38 移除最近对话（不删会话；取消置顶）。info：agentId(R)。
     */
    @PostMapping("/remove.do")
    public Result remove(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer agentId = MapUtils.getInteger(json, "agentId");
        try {
            userConversationService.removeFromRecentList(userInfo.getUid(), agentId);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.51 切换会话模式。
     * <p>
     * 参数（info JSON）：conversationId(R)、modeType(R)
     */
    @PostMapping("/changeModeType.do")
    public Result changeModeType(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String conversationId = MapUtils.getString(json, "conversationId");
        Integer modeType = MapUtils.getInteger(json, "modeType");
        if (StringUtil.isEmpty(conversationId)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        if (modeType == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "modeType 不能为空");
        }
        try {
            userConversationService.changeModeType(userInfo.getUid(), conversationId, modeType);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 获取举报类型。info 无业务参数。
     */
    @PostMapping("/reportTypeList.do")
    public Result reportTypeList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            List<ConversationReportTypeItemDTO> list = conversationReportService.listEnabledTypes();
            Map<String, Object> data = new HashMap<>(1);
            data.put("list", list != null ? list : Collections.emptyList());
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 举报 AI 会话。info：conversationId(R)、typeId(C)、content(C)；typeId 与 content 不能同时为空。
     */
    @PostMapping("/report.do")
    public Result report(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json = parseInfoJson(info);
        if (json == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer conversationId = MapUtils.getInteger(json, "conversationId");
        if (conversationId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        Integer typeId = MapUtils.getInteger(json, "typeId");
        String content = MapUtils.getString(json, "content");
        try {
            Long reportId = conversationReportService.report(userInfo.getUid(), conversationId, typeId, content);
            Map<String, Object> data = new HashMap<>(1);
            data.put("reportId", reportId);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    private static UserInfo resolveUser(HttpServletRequest request, Map<String, Object> map) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return null;
        }
        return userInfo;
    }

    private static Map<String, Object> parseInfoJson(String info) {
        try {
            return JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return null;
        }
    }
}
