package com.cjsq.chat.controller;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.redis.RedisUtils;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.config.UploadProperties;
import com.cjsq.chat.constant.RedisKeyConstants;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.AgentService;
import com.cjsq.chat.service.DatasetUploadService;
import com.cjsq.chat.service.DifyChatService;
import com.cjsq.chat.service.FileListService;
import com.cjsq.chat.service.UserConversationService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;
import com.cjsq.chat.utils.LoadSysProperties;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.10 上传文档到指定文件夹。
 * <p>
 * uploadFiles.do：Form 表单 file(文件数组)、labelId(标签 id)。第一步 OSS 上传+入库，第二步文档-标签关联；第三、四步预留。
 */
@RestController
@RequestMapping("/app/dataset")
public class DatasetController {

    @Autowired
    private DatasetUploadService datasetUploadService;
    @Autowired
    private AgentService agentService;
    @Autowired
    private UploadProperties uploadProperties;
    @Autowired
    private FileListService fileListService;
    @Autowired
    private UserConversationService userConversationService;
    @Autowired
    private DifyChatService difyChatService;
    @Autowired(required = false)
    private RedisUtils redisUtils;
    
    /**
     * 3.16 获取专家分身 agent 列表，仅查询 open_flag=2（公开）的记录，分页。
     * <p>
     * info JSON（均可选除默认外）：
     * - pageSize(O) 每页条数，默认 10
     * - pageNum(O)  页码，从 1 开始，默认 1
     * - agentName(O) 专家名称模糊查询
     *
     * @return data.list、data.total、data.pageNum、data.pageSize；list 每项含 agentId, agentTag, agentName, agentLogo, agentDesc
     */
    @PostMapping("/agentList.do")
    public Result agentList(HttpServletRequest request, Map<String, Object> map, String info) {
        try {
            Map<String, Object> json;
            try {
                json = JSONUtils.json2Map(info != null ? info : "{}");
            } catch (Exception e) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
            }
            Integer pageSize = MapUtils.getInteger(json, "pageSize", 10);
            Integer pageNum = MapUtils.getInteger(json, "pageNum", 1);
            String agentName = MapUtils.getString(json, "agentName");
            return ResultUtil.success(agentService.getAgentList(pageSize, pageNum, agentName));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }


    /**
     * 3.9 获取文件夹文档列表
     * URL: /app/dataset/fileList.do
     * info JSON:
     * - labelId(R)  标签 id
     * - pageSize(O) 每页条数，默认 10
     * - pageNum(O)  页码，默认 1
     * - fileName(O) 文件名模糊查询
     * - date(C)     yyyy-MM-dd HH:mm:ss，第一页不传，后续页传上一次返回的 date
     */
    @PostMapping("/fileList.do")
    public Result fileList(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        String fileName = MapUtils.getString(json, "fileName");
        Integer pageSize = MapUtils.getInteger(json, "pageSize", 10);
        Integer pageNum = MapUtils.getInteger(json, "pageNum", 1);
        String dateStr = MapUtils.getString(json, "date");
        java.util.Date date = null;
        if (dateStr != null && !dateStr.isEmpty() && pageNum != 1) {
            try {
                date = java.sql.Timestamp.valueOf(dateStr);
            } catch (IllegalArgumentException ignore) {
                date = null;
            }
        }
        Map<String, Object> data = fileListService.getFileList(userInfo.getUid(), labelId, fileName, pageSize, pageNum, date);
        return ResultUtil.success(data);
    }
    
    
    /**
     * 3.10 上传文档到指定文件夹
     * <p>
     * 参数：file(R) 文件数组，labelId(R) 标签 id，与 info 平级 Form 字段。
     * 第一步：服务器获取文件 → 上传阿里云 OSS → 入库 t_user_refdataset_docment；
     * 第二步：增加文档关联标签库记录 t_user_docment_reflabel；
     * 第三步、第四步（Dify 工作流、元数据文档关联）预留。
     *
     * @return data 为本次入库的文档 id 列表（t_user_refdataset_docment.id）
     */
    @PostMapping("/uploadFiles.do")
    public Result uploadFiles(
            HttpServletRequest request,
            Map<String, Object> map,
            @RequestParam(value = "file", required = false) MultipartFile[] file, String info
            ) {
    	UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
        	return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        if (file == null || file.length == 0) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "请选择要上传的文件");
        }
        
        String fileName = MapUtils.getString(json, "fileName");
        
        long maxBytes = uploadProperties.getMaxFileSizeBytes();
        int maxMb = uploadProperties.getMaxFileSizeMb();
        for (MultipartFile f : file) {
            if (f != null && !f.isEmpty() && f.getSize() > maxBytes) {
                String name = f.getOriginalFilename();
                if(!StringUtil.isNullOrEmpty(fileName)) {
                	name=fileName;
                }
                return ResultUtil.error(ExceptionConst.FILE_SIZE_ERROR,
                        "单个文件大小不能超过 " + maxMb + "MB" + (name != null ? "：" + name : ""));
            }
        }
        try {
            List<Integer> docmentIds = datasetUploadService.uploadFiles(userInfo.getUid(), file, labelId,fileName);
            Map<String, Object> data = new HashMap<>();
            data.put("ids", docmentIds);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.47 引导页第四步上传文档到知识库。逻辑同 uploadFiles.do，labelId 由服务端指定默认「我的资料」文件夹。
     * <p>
     * 参数：file(R) 文件数组；info(O) 仅 fileName(C) 小程序用。无 labelId。
     */
    @PostMapping("/uploadFilesForGuide.do")
    public Result uploadFilesForGuide(
            HttpServletRequest request,
            Map<String, Object> map,
            @RequestParam(value = "file", required = false) MultipartFile[] file,
            String info) {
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
        if (file == null || file.length == 0) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "请选择要上传的文件");
        }
        String fileName = MapUtils.getString(json, "fileName");
        long maxBytes = uploadProperties.getMaxFileSizeBytes();
        int maxMb = uploadProperties.getMaxFileSizeMb();
        for (MultipartFile f : file) {
            if (f != null && !f.isEmpty() && f.getSize() > maxBytes) {
                String name = f.getOriginalFilename();
                if (!StringUtil.isNullOrEmpty(fileName)) {
                    name = fileName;
                }
                return ResultUtil.error(ExceptionConst.FILE_SIZE_ERROR,
                        "单个文件大小不能超过 " + maxMb + "MB" + (name != null ? "：" + name : ""));
            }
        }
        try {
            List<Integer> docmentIds = datasetUploadService.uploadFilesForGuide(userInfo.getUid(), file, fileName);
            Map<String, Object> data = new HashMap<>();
            data.put("ids", docmentIds);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    /**
     * 3.35 上传文本到知识库
     * <p>
     * 参数（info JSON）：text(R) 文本内容，fileName(R) 文件名称，labelId(R) 标签 id。
     */
    @PostMapping("/addText.do")
    public Result addText(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String text = MapUtils.getString(json, "text");
        if (StringUtil.isEmpty(text)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "text 不能为空");
        }
        String fileName = MapUtils.getString(json, "fileName");
        if (StringUtil.isEmpty(fileName)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "fileName 不能为空");
        }
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        try {
            Integer id = datasetUploadService.addText(userInfo.getUid(), text, fileName, labelId);
            Map<String, Object> data = new HashMap<>(1);
            data.put("id", id);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    /**
     * 3.11 复制文档到指定文件夹：已有文档与标签新增关联。
     * <p>
     * 参数（info JSON）：idList(R) 文档 id 数组 [1,2,3]，labelId(R) 标签 id。
     * 本系统写入 t_user_docment_reflabel；Dify 文档与元数据关联预留。
     *
     * @return data.addedCount 本次新增关联数量
     */
    @PostMapping("/copyFiles.do")
    public Result copyFiles(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        Object idListObj = json.get("idList");
        List<Integer> idList = new ArrayList<>();
        if (idListObj instanceof List) {
            for (Object o : (List<?>) idListObj) {
                if (o instanceof Number) {
                    idList.add(((Number) o).intValue());
                }
            }
        }
        if (idList.isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "idList 不能为空");
        }
        try {
            int addedCount = datasetUploadService.copyFiles(userInfo.getUid(), idList, labelId);
            Map<String, Object> data = new HashMap<>();
            data.put("addedCount", addedCount);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.12 移动文档到指定文件夹：解除文档与现有标签关联，再与目标标签建立关联。
     * <p>
     * 参数（info JSON）：idList(R) 文档 id 数组 [1,2,3]，labelId(R) 目标标签 id。
     * 本系统先删除 t_user_docment_reflabel 中该用户下这些文档的全部关联，再插入 (uid, labelId, fileId)；Dify 解除/新增元数据关联预留。
     *
     * @return data.movedCount 本次移动成功的文档数量
     */
    @PostMapping("/removeFiles.do")
    public Result removeFiles(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        Object idListObj = json.get("idList");
        List<Integer> idList = new ArrayList<>();
        if (idListObj instanceof List) {
            for (Object o : (List<?>) idListObj) {
                if (o instanceof Number) {
                    idList.add(((Number) o).intValue());
                }
            }
        }
        if (idList.isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "idList 不能为空");
        }
        try {
            int movedCount = datasetUploadService.moveFiles(userInfo.getUid(), idList, labelId);
            Map<String, Object> data = new HashMap<>();
            data.put("movedCount", movedCount);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }

    /**
     * 3.13 删除文件夹文档：解除文档与指定标签的关联关系。
     * <p>
     * 参数（info JSON）：idList(R) 文档 id 数组 [1,2,3]，labelId(R) 标签 id。
     * 本系统删除 t_user_docment_reflabel 中 (uid, labelId, fileId) 的关联；Dify 解除关联、解除后无其他标签时删除知识库文档均预留。
     *
     * @return data.unlinkedCount 本次解除的关联条数
     */
    @PostMapping("/deleteFiles.do")
    public Result deleteFiles(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        Object idListObj = json.get("idList");
        List<Integer> idList = new ArrayList<>();
        if (idListObj instanceof List) {
            for (Object o : (List<?>) idListObj) {
                if (o instanceof Number) {
                    idList.add(((Number) o).intValue());
                }
            }
        }
        if (idList.isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "idList 不能为空");
        }
        try {
            int unlinkedCount = datasetUploadService.deleteFiles(userInfo.getUid(), idList, labelId);
            Map<String, Object> data = new HashMap<>();
            data.put("unlinkedCount", unlinkedCount);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.25 新增会话。调用 Dify 会话前先调用本接口获取 conversationId 和 agentId。
     * <p>
     * 参数（info JSON）：agentId(R) agent id，type(C) 1 正常聊天 2 会话训练（默认 1），modeType(C) 会话模式 1/2/3。
     *
     * @return data.conversationId 本系统会话 id；data.welcomeText 欢迎语（Dify /v1/parameters 开场白，失败时回退系统配置）
     */
    @PostMapping("/addConversation.do")
    public Result addConversation(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer agentId = MapUtils.getInteger(json, "agentId");
        if (agentId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "agentId 不能为空");
        }
        // 1 正常聊天 2 会话训练，默认 1（兼容旧端 0）
        Integer type = MapUtils.getInteger(json, "type", 1);
        Integer modeType = MapUtils.getInteger(json, "modeType");
        try {
            Map<String, Object> data = userConversationService.addConversation(userInfo.getUid(), agentId, type, modeType);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.24 停止响应。调用 Dify POST /v1/chat-messages/{task_id}/stop。
     * <p>
     * 参数（info JSON）：taskId(R) 任务 id。
     *
     * @return 成功返回 data=null
     */
    @PostMapping("/messsageStop.do")
    public Result messsageStop(HttpServletRequest request, Map<String, Object> map, String info) {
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
        String taskId = MapUtils.getString(json, "taskId");
        if (taskId == null || taskId.trim().isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "taskId 不能为空");
        }
        taskId = taskId.trim();
        if (redisUtils != null) {
            String stopKey = RedisKeyConstants.creatKey("messagestop_", taskId);
            int cacheSec = 600;
            try {
                String t = LoadSysProperties.get("messageStopCacheTime");
                if (t != null && !t.isEmpty()) cacheSec = Integer.parseInt(t);
            } catch (Exception ignored) {
            }
            redisUtils.set(stopKey, "1", Duration.ofSeconds(cacheSec));
        }
        try {
            difyChatService.stopChat(taskId, userInfo.getUid());
            return ResultUtil.success(null);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    @RequestMapping({ "/deleteConversation.do" })
	public Object deleteConversation(HttpServletRequest request, Map<String, Object> map, String info)
			throws Exception {

		UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		Integer uid = userInfo.getUid();
		if (uid == null) {
			return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "uid为空");
		}
		Map<String, Object> json = JSONUtils.json2Map(info);
		String conversationId = MapUtils.getString(json, "conversationId");
		if (StringUtil.isNullOrEmpty(conversationId)) {
			return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId为空");
		}
		Map<String, Object> param = new HashMap<>(6);
		param.put("uid", conversationId);
		param.put("id", conversationId);
		userConversationService.deleteUserConversation(param);
		return ResultUtil.success();

	}
    
    /**
     * 3.22 获取用户会话列表。type=0、conversation_name 非空。
     * <p>
     * 参数（info JSON）：pageSize(O) 默认 10，pageNum(O) 默认 1，date(O) yyyy-MM-dd HH:mm:ss 分页时传；
     * agentId(O) 专家 id，不传则按当前登录用户在 t_user_agent 下的专家 id 过滤；传则只查该专家下会话。
     *
     * @return data.list 每项含 conversationId, conversationName, agentName, agentLogo, agentId, updateDate；data.date 分页用
     */
    @PostMapping("/conversationList.do")
    public Result conversationList(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Map<String, Object> param = new HashMap<>(6);
        param.put("uid", userInfo.getUid());
        param.put("pageSize", MapUtils.getInteger(json, "pageSize", 10));
        param.put("pageNum", MapUtils.getInteger(json, "pageNum", 1));
        param.put("type", MapUtils.getInteger(json, "type", 1));
        param.put("agentId", MapUtils.getInteger(json, "agentId"));
        String dateStr = MapUtils.getString(json, "date");
        if (dateStr != null && !dateStr.isEmpty()) {
            try {
                param.put("date", java.sql.Timestamp.valueOf(dateStr.replace("T", " ")));
            } catch (Exception ignored) {
            }
        }
        try {
            Map<String, Object> data = userConversationService.getConversationList(param);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    /**
     * 3.21 获取用户会话消息列表。调用 Dify 接口，conversation_id 使用 t_user_conversations.ai_conversation_id。
     * <p>
     * 参数（info JSON）：conversationId(R) 本系统 id 或 ai_conversation_id；pageSize(O) 默认 10；pageNum(O) 默认 1；
     * lastMsgId(O) 分页时传上一页返回的 lastMsgId。
     *
     * @return data.list 每项含 end、isMe、content、question；data.lastMsgId 分页用；data.agentName、data.agentLogo、data.markCount；data.date 查询时间
     */
    @PostMapping("/conversationDetail.do")
    public Result conversationDetail(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Map<String, Object> param = new HashMap<>(6);
        param.put("uid", userInfo.getUid());
        param.put("conversationId", MapUtils.getString(json, "conversationId"));
        param.put("lastMsgId", MapUtils.getString(json, "lastMsgId"));
        param.put("pageSize", MapUtils.getInteger(json, "pageSize", 10));
        param.put("pageNum", MapUtils.getInteger(json, "pageNum", 1));
        try {
            Map<String, Object> data = userConversationService.getConversationDetail(param);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    
    
    /**
     * 3.36 一键上传会话到知识库
     * <p>
     * 参数（info JSON）：conversationId(R) 会话 id，labelId(R) 标签 id。
     */
    @PostMapping("/uploadConversationToDataset.do")
    public Result uploadConversationToDataset(HttpServletRequest request, Map<String, Object> map, String info) {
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
        Integer labelId = MapUtils.getInteger(json, "labelId");
        if (labelId == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "labelId 不能为空");
        }
        try {
            Integer id = datasetUploadService.uploadConversationToDataset(userInfo.getUid(), conversationId, labelId);
            Map<String, Object> data = new HashMap<>(1);
            data.put("id", id);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
        }
    }
    

}
