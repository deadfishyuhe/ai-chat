package com.cjsq.chat.controller;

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
import com.cjsq.chat.dto.AgentAnalysisTraitItemDTO;
import com.cjsq.chat.dto.AgentDimensionResDTO;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.AgentService;
import com.cjsq.chat.service.AiAgentService;
import com.cjsq.chat.service.CoreSkillService;
import com.cjsq.chat.service.ModelMaturityService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.28 获取个人资料；3.29 保存专家资料（路径沿用 /app/agent）。
 * <p>
 * detail.do：info 可选 agentId；返回 data.agentInfo。
 * save.do：info 内 agentName(R)、categoryId(R) 等，见 3.29 接口文档。
 */
@RestController
@RequestMapping("/app/agent")
public class AgentController {

    @Autowired
    private AgentService agentService;
    @Autowired
    private AiAgentService aiAgentService;
    @Autowired
    private CoreSkillService coreSkillService;
    @Autowired
    private ModelMaturityService modelMaturityService;

    /**
     * 3.35 获取思维模型进度。
     * <p>
     * URL: /app/agent/maturity.do<br>
     * info：agentId(R，已登录时) 专家 id。<br>
     * 未登录允许调用，返回 status=0 及对应文案/0 分。<br>
     * data：title(R)、subTitle(R)、maturityScore(R)、maturityText(R)、status(R)；
     * status 0 未创建 / 1 更新中 / 2 已完成；百分比各状态均读成熟度快照表。
     */
    @PostMapping("/maturity.do")
    public Result maturity(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.success(modelMaturityService.getGuestMaturityProgress());
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer agentId = MapUtils.getInteger(json, "agentId");
        if (agentId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "agentId为空");
        }
        try {
            return ResultUtil.success(modelMaturityService.getMaturityProgress(agentId));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }


    /**
     * 3.28 获取个人资料。uid 从登录态获取。
     * info JSON：agentId(O) 不传则查本人；传入则查指定专家（非本人须 open_flag=2）。
     * agentInfo 另含 subTitle、digitalTwinDesc、verified；律师另含 firmId、roleId。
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
        Integer agentId = MapUtils.getInteger(json, "agentId");
        try {
            return ResultUtil.success(agentService.getDetail(userInfo.getUid(),agentId));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.29 保存专家资料。agentName(R)、categoryId(R)；coreSkills 最多 4 项。
     * firmId/roleId 律师可选（旧包不传不改库、不报错）；律师已绑定机构后不可更换/清空。非律师保存时清空。
     * 律师的 tagIds 为三级标签，服务端同时写入对应二级。
     */
    @PostMapping("/save.do")
    public Result save(HttpServletRequest request, Map<String, Object> map, String info) {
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
        try {
            agentService.save(userInfo.getUid(), json);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 七维能力画像列表。uid 从登录态获取，通过 uid 查 t_user_agent 得 agentId，再查 ai_agent 取内容。
     * 内容为空也返回 icon 和 dimensionName。
     *
     * @return data.list 7 条记录，每项含 dimensionKey, dimensionName, icon, content
     */
    @PostMapping("/capability.do")
    public Result capability(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            List<AgentDimensionResDTO> list = aiAgentService.getDimensionListByUid(userInfo.getUid());
            Map<String, Object> data = new HashMap<>();
            data.put("list", list);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.33 获取专家时薪。返回 hourlyRate、estimatedEarnings（按 commission_rate 计算）、openFlag。
     */
    @PostMapping("/getPricing.do")
    public Result getPricing(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(agentService.getPricing(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.34 设置专家时薪。info 内 hourlyRate(R)、openFlag(R) 0 不公开 1 公开。
     */
    @PostMapping("/setPricing.do")
    public Result setPricing(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Object hourlyRateObj = json.get("hourlyRate");
        String hourlyRate = hourlyRateObj != null ? hourlyRateObj.toString() : null;
        try {
            agentService.setPricing(userInfo.getUid(), hourlyRate);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    @PostMapping("/getOpenFlag.do")
    public Result getOpenFlag (HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(agentService.getOpenFlag(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    @PostMapping("/setOpenFlag.do")
    public Result setOpenFlag (HttpServletRequest request, Map<String, Object> map, String info) {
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
        Object openFlagObj = json.get("openFlag");
        Integer openFlag = openFlagObj instanceof Number ? ((Number) openFlagObj).intValue() : null;
        try {
            agentService.setOpenFlag(userInfo.getUid(),openFlag);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.22 专家个人分析。
     * <p>
     * info JSON：agentId(O) 专家 id，不传则查当前登录用户自己的专家；传入则查指定专家（非本人时需公开）。
     *
     * @return data.list 两条：心理特质（psych）、风格输出（soul），每项含 logo、title、tags、description
     */
    @PostMapping("/analysis/traits.do")
    public Result analysisTraits(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer agentId = MapUtils.getInteger(json, "agentId");
        try {
            List<AgentAnalysisTraitItemDTO> list = aiAgentService.getAnalysisTraitsByUid(userInfo.getUid(), agentId);
            Map<String, Object> data = new HashMap<>();
            data.put("list", list);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.23 专家五维图谱分析。数据与 {@link #analysisTraits} 同源模式。
     * <p>
     * info JSON：agentId(O) 专家 id，不传则查当前登录用户自己的专家；传入则查指定专家（非本人时需公开）。
     *
     * @return data.list 固定 5 条；totalCallNum、totalVisitNum 与 homePage 口径一致
     */
    @PostMapping("/analysis/fiveDimension.do")
    public Result analysisFiveDimension(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer agentId = MapUtils.getInteger(json, "agentId");
        try {
            return ResultUtil.success(aiAgentService.getFiveDimensionAnalysisData(userInfo.getUid(), agentId));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    
    /**
     * 3.34 获取分享二维码。优先返回库中 qrcode_url/link_url；若 qrcode_url 为空则按配置生成并回写。
     *
     * @return data.img、linkUrl、title、subTitle、logo
     */
    @PostMapping("/shareQrcode.do")
    public Result shareQrcode(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(agentService.getShareQrcodeInfo(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.22 获取核心技能列表。
     *
     * @return data.list 每项含 id、skillName
     */
    @PostMapping("/coreSkillList.do")
    public Result coreSkillList(HttpServletRequest request, Map<String, Object> map, String info) {
        try {
            return ResultUtil.success(coreSkillService.getCoreSkillList());
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.30 保存弹窗基本信息。agentName(R)、agentDesc(C)。
     */
    @PostMapping("/savePopup.do")
    public Result savePopup(HttpServletRequest request, Map<String, Object> map, String info) {
        return saveAgentBasic(request, map, info, (uid, json) -> agentService.savePopup(uid, json));
    }

    /**
     * 3.31 保存引导第一步基本信息。agentName(R)、agentDesc(R)、agentLogo(C)。
     */
    @PostMapping("/saveStepOne.do")
    public Result saveStepOne(HttpServletRequest request, Map<String, Object> map, String info) {
        return saveAgentBasic(request, map, info, (uid, json) -> agentService.saveStepOne(uid, json));
    }

    /**
     * 3.32 个人资料保存基本信息。agentName(R)、agentDesc(C)、agentLogo(C)。
     */
    @PostMapping("/saveBaseInfo.do")
    public Result saveBaseInfo(HttpServletRequest request, Map<String, Object> map, String info) {
        return saveAgentBasic(request, map, info, (uid, json) -> agentService.saveBaseInfo(uid, json));
    }

    private Result saveAgentBasic(HttpServletRequest request, Map<String, Object> map, String info,
            AgentBasicSaveHandler handler) {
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
        try {
            handler.save(userInfo.getUid(), json);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    @FunctionalInterface
    private interface AgentBasicSaveHandler {
        void save(Integer uid, Map<String, Object> params);
    }

    /**
     * 3.80 获取专家环信账号。info：agentId(R)；data：imUser(R)。
     */
    @PostMapping("/getMsgAccount.do")
    public Result getMsgAccount(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer agentId = MapUtils.getInteger(json, "agentId");
        if (agentId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "agentId为空");
        }
        try {
            return ResultUtil.success(agentService.getMsgAccount(agentId));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.88 通过环信账号获取专家 agentId。info：imUser(R)；data：agentId(R)。
     */
    @PostMapping("/getAgentIdByImUser.do")
    public Result getAgentIdByImUser(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String imUser = MapUtils.getString(json, "imUser");
        if (StringUtil.isEmpty(imUser)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "imUser为空");
        }
        try {
            return ResultUtil.success(agentService.getAgentIdByImUser(imUser));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.27 获取专家主页。支持游客（uid 为空，subscribeFlag=0）；分享可访问任意专家；info：agentId(R)。
     * agentInfo 另含 digitalTwinDesc、tagNameList、subTitle、verified。律师的 tagNameList 为三级标签。
     */
    @PostMapping("/homePage.do")
    public Result homePage(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        Integer uid = userInfo != null ? userInfo.getUid() : null;
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer agentId = MapUtils.getInteger(json, "agentId");
        try {
            return ResultUtil.success(agentService.getAgentHomePage(uid, agentId));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.40 专家广场分类列表。支持游客；仅含 open_flag=2 且已维护 category_id 的专家所用分类；含虚拟 -1/-2 与二级「全部」。
     */
    @PostMapping("/categoryList.do")
    public Result categoryList(HttpServletRequest request, Map<String, Object> map, String info) {
        try {
            return ResultUtil.success(agentService.getCategoryList());
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.41 专家广场搜索列表。支持游客（uid 为空）；searchText 模糊匹配名称/领域/简介；firstCategoryId/subCategoryId 含 -1/-2。
     */
    @PostMapping("/searchList.do")
    public Result searchList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        Integer uid = userInfo != null ? userInfo.getUid() : null;
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String searchText = MapUtils.getString(json, "searchText");
        Integer firstCategoryId = MapUtils.getInteger(json, "firstCategoryId");
        Integer subCategoryId = MapUtils.getInteger(json, "subCategoryId");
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
            return ResultUtil.success(agentService.searchAgentList(uid, searchText,
                    firstCategoryId, subCategoryId, pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.84 专家获取待批注共享会话列表。须登录；info：pageSize(O)、pageNum(O)、date(O) 翻页锚点。
     * 仅返回已同意共享且已有真实 AI 会话内容（conversation_name、ai_conversation_id 非空）的会话。
     */
    @PostMapping("/openConversationList.do")
    public Result openConversationList(HttpServletRequest request, Map<String, Object> map, String info) {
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
            return ResultUtil.success(
                    agentService.getOpenConversationList(userInfo.getUid(), pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.39 首页推荐专家列表。须登录；info：pageSize(O)、pageNum(O)、date(O) 翻页锚点。
     * list 项含 agentDesc(C)、tagNameList(C，分类关联标签名最多 2 条)。
     */
    @PostMapping("/recommendList.do")
    public Result recommendList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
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
            return ResultUtil.success(agentService.getRecommendList(pageSize, pageNum, date));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.42 订阅/取消订阅专家。info：agentId(R)、type(R) 1 订阅 0 取消。
     */
    @PostMapping("/subscribe.do")
    public Result subscribe(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.USER_NOT_EXIST, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer agentId = MapUtils.getInteger(json, "agentId");
        Integer type = MapUtils.getInteger(json, "type");
        try {
            agentService.subscribe(userInfo.getUid(), agentId, type);
            return ResultUtil.success();
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

}
