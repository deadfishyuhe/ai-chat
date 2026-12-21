package com.cjsq.chat.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
import com.cjsq.chat.dto.LabelAddDataDTO;
import com.cjsq.chat.dto.LabelListDataDTO;
import com.cjsq.chat.dto.MsgRefLabelTreeNodeDTO;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.LabelService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 接口规范 3.6 新增文件夹
 * URL: /app/label/add.do
 * 参数：labelName(R), type(R) 1 pk 2 fk, parentLabelId(C) 为空则根据 type 取根标签 id
 * 返回：data.labelId
 */
@RestController
@RequestMapping("/app/label")
public class LabelController {

    private static final Logger log = LoggerFactory.getLogger(LabelController.class);

    @Autowired
    private LabelService labelService;

    @RequestMapping("/add.do")
    public Result add(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            log.warn("[label/add] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String labelName = StringUtil.trimToEmpty(MapUtils.getString(json, "labelName"));
        Integer type = MapUtils.getInteger(json, "type");
        //Integer parentLabelId = MapUtils.getInteger(json, "parentLabelId");
        Integer parentLabelId =null;
        if (StringUtil.isEmpty(labelName)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "标签名称不能为空");
        }
        if (type == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "type 不能为空");
        }
        if (type != 1 && type != 2) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "type 仅支持 1 或 2");
        }

        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Integer uid = userInfo.getUid();

        try {
            LabelAddDataDTO data = labelService.addLabel(uid, labelName, type, parentLabelId);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.8 修改文件夹名称
     * info: labelName(R), labelId(R)
     */
    @RequestMapping("/modify.do")
    public Result modify(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            log.warn("[label/modify] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String labelName = StringUtil.trimToEmpty(MapUtils.getString(json, "labelName"));
        Integer labelId = MapUtils.getInteger(json, "labelId");

        if (StringUtil.isEmpty(labelName)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "标签名称不能为空");
        }
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }

        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Integer uid = userInfo.getUid();

        try {
            labelService.modifyLabel(uid, labelId, labelName);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.7 删除文件夹
     * info: labelId(R)。仅当当前文件夹及所有子文件夹在 t_user_docment_reflabel 中均无关联时允许删除，并同时删除子文件夹。
     */
    @RequestMapping("/delete.do")
    public Result delete(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            log.warn("[label/delete] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Integer uid = userInfo.getUid();
        try {
            labelService.deleteLabel(uid, labelId);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.5 获取文件夹列表：仅 view_flag=1；type 不传查全部，1/2 查对应知识库；type=1/2 根与直接子级展平为同级。
     */
    @RequestMapping("/list.do")
    public Result list(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            log.warn("[label/list] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer type = MapUtils.getInteger(json, "type");
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Integer uid = userInfo.getUid();
        try {
            LabelListDataDTO data = labelService.getLabelList(uid, type);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.28 会话打标签。info: conversationId(R), labelIdList(C) 标签 id 数组，空则删除该会话全部标签。
     */
    @RequestMapping("/msgAddLabels.do")
    public Result msgAddLabels(HttpServletRequest request, Map<String, Object> map, String info) {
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
            log.warn("[label/msgAddLabels] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer conversationId = MapUtils.getInteger(json, "conversationId");
        if (conversationId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        List<Integer> labelIdList = new ArrayList<>();
        Object labelIdListObj = json.get("labelIdList");
        if (labelIdListObj instanceof List) {
            for (Object o : (List<?>) labelIdListObj) {
                if (o instanceof Number) {
                    labelIdList.add(((Number) o).intValue());
                }
            }
        }
        try {
            labelService.msgAddLabels(userInfo.getUid(), conversationId, labelIdList);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.27 获取会话文件夹列表。按 list.do 逻辑获取标签树，根据 t_user_conversation_reflabel 设置 selectFlag。
     * info: conversationId(C) 会话 id，可选；不传则 selectFlag 均为 false。
     */
    @RequestMapping("/msgRefList.do")
    public Result msgRefList(HttpServletRequest request, Map<String, Object> map, String info) {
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
            log.warn("[label/msgRefList] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer conversationId = MapUtils.getInteger(json, "conversationId");
        if(conversationId==null) {
        	return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId为空");
        }
        try {
            List<MsgRefLabelTreeNodeDTO> list = labelService.getMsgRefList(userInfo.getUid(), conversationId);
            Map<String, Object> data = new HashMap<>();
            data.put("list", list);
            data.put("selectAllFlag", labelService.getMsgRefSelectAllFlag(userInfo.getUid(), list));
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

}
