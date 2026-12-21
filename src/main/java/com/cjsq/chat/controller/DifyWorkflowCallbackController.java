package com.cjsq.chat.controller;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.dto.MetadataSummaryJsonCallbackRequest;
import com.cjsq.chat.service.AiAgentService;
import com.cjsq.chat.service.CrawlTaskService;
import com.cjsq.chat.service.DifyWorkflowDocumentService;
import com.cjsq.chat.service.LabelService;
import com.cjsq.chat.service.RetrievalInputInfoService;
import com.cjsq.chat.service.UserConversationService;

/**
 * Dify 工作流回调专用 Controller。
 * <p>
 * 由 Dify 工作流通过 HTTP form 表单调用，不走 info/auth/sign，只在 Filter 中校验 Bearer，
 * 并根据回调参数 docId、difyDocId 回写 t_user_refdataset_docment.document_id。
 */
@RestController
@RequestMapping("/app/dify")
public class DifyWorkflowCallbackController {

    private static final Logger log = LoggerFactory.getLogger(DifyWorkflowCallbackController.class);

    @Autowired
    private DifyWorkflowDocumentService difyWorkflowDocumentService;
    @Autowired
    private LabelService labelService;
    @Autowired
    private AiAgentService aiAgentService;
    @Autowired
    private UserConversationService userConversationService;
    @Autowired
    private RetrievalInputInfoService retrievalInputInfoService;
    @Autowired
    private CrawlTaskService crawlTaskService;

    /**
     * 工作流回调入口：普通 form 表单提交。
     *
     * @param docId    本系统文档 id（t_user_refdataset_docment.id）
     * @param difyDocId Dify 知识库文档 id（document_id）
     */
    @PostMapping("/updateDocIdCallback.ac")
    public String updateDocIdCallback(
            @RequestParam(name = "docId", required = true) String docId,
            @RequestParam(name = "difyDocId", required = true) String difyDocId,@RequestParam(name = "batch", required = true) String batch) {
        log.info("[DifyWorkflowCallback] docId={} difyDocId={} batch={}", docId, difyDocId,batch);
        try {
            difyWorkflowDocumentService.updateDocumentIdFromCallback(Integer.valueOf(docId), difyDocId,batch);
        } catch (Exception e) {
            log.error("[DifyWorkflowCallback] update failed docId={} difyDocId={}", docId, difyDocId, e);
        }
        // 收到即返回 success，工作流仅根据 HTTP 200/响应体 success 判断成功
        return "success";
    }
    
    /**
     * Dify 回调：根据 metadata_id 更新 t_user_dataset_label.summary_text。
     * 所有请求参数为 String 且必填，非空校验不通过返回 fail。
     */
    @PostMapping("/metadataSummaryCallback.ac")
    public String metadataSummaryCallback(
            @RequestParam(name = "metadata_id", required = true) String metadataId,
            @RequestParam(name = "summary_text", required = true) String summaryText) {
        if (metadataId == null || metadataId.trim().isEmpty()
                || summaryText == null || summaryText.trim().isEmpty()) {
            log.warn("[DifyMetadataCallback] invalid params metadata_id={} summaryLen={}",
                    metadataId, summaryText == null ? 0 : summaryText.length());
            return "fail";
        }
        log.info("[DifyMetadataCallback] metadata_id={} summaryLen={}",
                metadataId, summaryText.length());
        try {
            labelService.updateSummaryByMetadataId(metadataId.trim(), summaryText);
        } catch (Exception e) {
            log.error("[DifyMetadataCallback] update failed metadata_id={}", metadataId, e);
            return "fail";
        }
        return "success";
    }
    
    /**
     * 与 {@link #metadataSummaryCallback} 业务相同，但接受 JSON Body（Dify HTTP 节点选 application/json 时使用）。
     * <p>
     * 请求头：Content-Type: application/json；Authorization: Bearer 与 {@code /app/dify/*} 其它回调一致。
     * Body 示例：{@code {"metadata_id":"xxx","summary_text":"..."}}
     */
    @PostMapping(value = "/metadataSummaryJsonCallback.ac", consumes = MediaType.APPLICATION_JSON_VALUE)
    public String metadataSummaryJsonCallback(@RequestBody MetadataSummaryJsonCallbackRequest body) {
        if (body == null) {
            log.warn("[DifyMetadataCallbackJson] body is null");
            return "fail";
        }
        String metadataId = body.getMetadataId();
        String summaryText = body.getSummaryText();
        if (metadataId == null || metadataId.trim().isEmpty()
                || summaryText == null || summaryText.trim().isEmpty()) {
            log.warn("[DifyMetadataCallbackJson] invalid params metadata_id={} summaryLen={}",
                    metadataId, summaryText == null ? 0 : summaryText.length());
            return "fail";
        }
        log.info("[DifyMetadataCallbackJson] metadata_id={} summaryLen={}",
                metadataId, summaryText.length());
        try {
            labelService.updateSummaryByMetadataId(metadataId.trim(), summaryText);
        } catch (Exception e) {
            log.error("[DifyMetadataCallbackJson] update failed metadata_id={}", metadataId, e);
            return "fail";
        }
        return "success";
    }
    
    /**
     * Dify 回调：更新 Personal Model（五维）summary_text。
     * 规则：将参数名拼接 _uid 得到 ai_metadata_name，如 identify_1；再用 uid+ai_metadata_name 定位记录并更新 summary_text。
     */
    @PostMapping("/updatePersonalModel.ac")
    public String updatePersonalModel(
            @RequestParam(name = "uid", required = true) String uid,
            @RequestParam(name = "identify", required = false) String identify,
            @RequestParam(name = "soul", required = false) String soul,
            @RequestParam(name = "psych", required = false) String psych,
            @RequestParam(name = "cognition", required = false) String cognition,
            @RequestParam(name = "logic", required = false) String logic,
            @RequestParam(name = "decide", required = false) String decide,
            @RequestParam(name = "social", required = false) String social,
            @RequestParam(name = "evolution", required = false) String evolution) {
        if (uid == null || uid.trim().isEmpty()) {
            return "fail";
        }
        Integer uidInt;
        try {
            uidInt = Integer.valueOf(uid.trim());
        } catch (Exception e) {
            log.warn("[DifyPersonalModelCallback] invalid uid={}", uid);
            return "fail";
        }
        int updated = 0;
        try {
            updated += updatePersonalModelOne(uidInt, "identify", identify);
            updated += updatePersonalModelOne(uidInt, "soul", soul);
            updated += updatePersonalModelOne(uidInt, "psych", psych);
            updated += updatePersonalModelOne(uidInt, "cognition", cognition);
            updated += updatePersonalModelOne(uidInt, "logic", logic);
            updated += updatePersonalModelOne(uidInt, "decide", decide);
            updated += updatePersonalModelOne(uidInt, "social", social);
            updated += updatePersonalModelOne(uidInt, "evolution", evolution);
        } catch (Exception e) {
            log.error("[DifyPersonalModelCallback] update failed uid={}", uidInt, e);
            return "fail";
        }
        log.info("[DifyPersonalModelCallback] uid={} updatedRows={}", uidInt, updated);
        return "success";
    }

    private int updatePersonalModelOne(Integer uid, String key, String value) {
        if (value == null || value.trim().isEmpty()) return 0;
//        if(value.contains("invalid literal for")) {
//        	return 0;
//        }
//        
        String aiMetadataName = key + "_" + uid;
        labelService.updateSummaryByUidAndAiMetadataName(uid, aiMetadataName, value.trim());
        return 1;
    }
    
    /**
     * Dify 回调：更新 ai_agent 汇总字段（metaName 对应列），若无记录先插入再更新。
     */
    @PostMapping("/updateAiAgentInfo.ac")
    public String updateAiAgentInfo(
            @RequestParam(name = "uid", required = true) String uid,
            @RequestParam(name = "metaName", required = true) String metaName,
            @RequestParam(name = "content", required = true) String content) {
        if (uid == null || uid.trim().isEmpty() || metaName == null || metaName.trim().isEmpty()
                || content == null || content.trim().isEmpty()) {
            return "fail";
        }
        Integer uidInt;
        try {
            uidInt = Integer.valueOf(uid.trim());
        } catch (Exception e) {
            log.warn("[DifyAiAgentCallback] invalid uid={}", uid);
            return "fail";
        }
        try {
            aiAgentService.upsertAiAgentField(uidInt, metaName.trim(), content.trim());
        } catch (Exception e) {
            log.error("[DifyAiAgentCallback] update failed uid={} metaName={}", uidInt, metaName, e);
            return "fail";
        }
        return "success";
    }
    
    /**
     * Dify 回调：回填 ai_conversation_id 与本系统 conversation_id 绑定。
     *
     * @param conversationId    本系统会话 id（t_user_conversations.id）
     * @param aiConversationId Dify 会话 id
     * @param conversationName 会话名称（截取前 20 字符保存，可选）
     */
    @PostMapping("/updateConversationCallback.ac")
    public String updateConversationCallback(
            @RequestParam(name = "conversationId", required = true) String conversationId,
            @RequestParam(name = "aiConversationId", required = true) String aiConversationId,
            @RequestParam(name = "conversationName", required = false) String conversationName) {
        if (conversationId == null || conversationId.trim().isEmpty()
                || aiConversationId == null || aiConversationId.trim().isEmpty()) {
            log.warn("[DifyConversationCallback] invalid params conversationId={} aiConversationId={}",
                    conversationId, aiConversationId);
            return "fail";
        }
        Integer convId;
        try {
            convId = Integer.valueOf(conversationId.trim());
        } catch (Exception e) {
            log.warn("[DifyConversationCallback] invalid conversationId={}", conversationId);
            return "fail";
        }
        log.info("[DifyConversationCallback] conversationId={} aiConversationId={} conversationName={}",
                convId, aiConversationId, conversationName);
        try {
            int rows = userConversationService.updateAiConversationById(convId, aiConversationId.trim(), conversationName);
            log.info("[DifyConversationCallback] updated rows={}", rows);
            return rows > 0 ? "success" : "fail";
        } catch (Exception e) {
            log.error("[DifyConversationCallback] update failed conversationId={} aiConversationId={}",
                    convId, aiConversationId, e);
            return "fail";
        }
    }
    
    /**
     * Dify 工作流获取检索入参：根据 conversationId（会话 id）、query 生成 retrieval 模型 JSON。
     * 标签逻辑：会话关联标签+子标签；若会话无关联标签，则使用用户 type=1 标签及其子标签。
     */
    @PostMapping("/getRetrievalInputInfo.ac")
    public String getRetrievalInputInfo(
            @RequestParam(name = "conversationId", required = true) String conversationId,
            @RequestParam(name = "query", required = true) String query) {
        log.info("[getRetrievalInputInfo] conversationId={} queryLen={}", conversationId, query != null ? query.length() : 0);
        return retrievalInputInfoService.createRetrievalInputInfo(conversationId, query);
    }
    
    
    @PostMapping(value = "/saveMsgRefDocments.ac")
	public String saveMsgRefDocments(@RequestParam(name = "result", required = true) String result,@RequestParam(name = "conversationId", required = true) String conversationId,@RequestParam(name = "messageId", required = true) String messageId) {
		log.info("messageId {}  2222result {} ", messageId,result);
		Map<String, Object> param=new HashMap<>();
		param.put("result", result);
		param.put("messageId", messageId);
		param.put("conversationId", conversationId);
		param.put("frontSeq", MDC.get("frontSeq"));
//		try {
//			datasetService.saveMessageRefDoc(param);
//		} catch (Exception e) {
//			log.error(e.getMessage(),e);
//		}
		return "success";
	}
	
    /**
     * Dify 回调：根据 conversationId 更新会话提纲 out_line。
     *
     * @param conversationId 本系统会话 id（t_user_conversations.id）
     * @param outLine        提纲内容
     */
    @PostMapping("/updateConversationOutlineCallback.ac")
    public String updateConversationOutlineCallback(
            @RequestParam(name = "conversationId", required = true) String conversationId,
            @RequestParam(name = "outLine", required = true) String outLine) {
        if (conversationId == null || conversationId.trim().isEmpty()
                || outLine == null || outLine.trim().isEmpty()) {
            log.warn("[DifyConversationOutlineCallback] invalid params conversationId={} outLineLen={}",
                    conversationId, outLine == null ? 0 : outLine.length());
            return "fail";
        }
        Integer convId;
        try {
            convId = Integer.valueOf(conversationId.trim());
        } catch (Exception e) {
            log.warn("[DifyConversationOutlineCallback] invalid conversationId={}", conversationId);
            return "fail";
        }
        try {
            int rows = userConversationService.updateOutLineByConversationId(convId, outLine);
            log.info("[DifyConversationOutlineCallback] conversationId={} outLineLen={} updatedRows={}",
                    convId, outLine.length(), rows);
            return rows > 0 ? "success" : "fail";
        } catch (Exception e) {
            log.error("[DifyConversationOutlineCallback] update failed conversationId={}", convId, e);
            return "fail";
        }
    }
    
    /**
     * Dify 回调：根据 conversationId 更新会话资料 referencest。
     *
     * @param conversationId 本系统会话 id（t_user_conversations.id）
     * @param referencest    会话资料内容
     */
    @PostMapping("/updateConversationReferencestCallback.ac")
    public String updateConversationReferencestCallback(
            @RequestParam(name = "conversationId", required = true) String conversationId,
            @RequestParam(name = "referencest", required = true) String referencest) {
        if (conversationId == null || conversationId.trim().isEmpty()
                || referencest == null || referencest.trim().isEmpty()) {
            log.warn("[DifyConversationReferencestCallback] invalid params conversationId={} referencestLen={}",
                    conversationId, referencest == null ? 0 : referencest.length());
            return "fail";
        }
        Integer convId;
        try {
            convId = Integer.valueOf(conversationId.trim());
        } catch (Exception e) {
            log.warn("[DifyConversationReferencestCallback] invalid conversationId={}", conversationId);
            return "fail";
        }
        try {
            int rows = userConversationService.updateReferencestByConversationId(convId, referencest);
            log.info("[DifyConversationReferencestCallback] conversationId={} referencestLen={} updatedRows={}",
                    convId, referencest.length(), rows);
            return rows > 0 ? "success" : "fail";
        } catch (Exception e) {
            log.error("[DifyConversationReferencestCallback] update failed conversationId={}", convId, e);
            return "fail";
        }
    }
    
    
    /**
     * Dify 抓取工作流回调：回传抓取内容，服务端负责上传 OSS 并更新 t_user_crawl_task。
     *
     * @param taskId       抓取任务 id
     * @param content      抓取内容（成功时必填）
     * @param errorMessage 失败信息（失败时可传）
     */
    @PostMapping("/crawlTaskContentCallback.ac")
    public String crawlTaskContentCallback(
            @RequestParam(name = "taskId", required = true) String taskId,
            @RequestParam(name = "content", required = false) String content,
            @RequestParam(name = "errorMessage", required = false) String errorMessage) {
        if (taskId == null || taskId.trim().isEmpty()) {
            log.warn("[DifyCrawlCallback] invalid taskId={}", taskId);
            return "fail";
        }
        Long tid;
        try {
            tid = Long.valueOf(taskId.trim());
        } catch (Exception e) {
            log.warn("[DifyCrawlCallback] invalid taskId={}", taskId);
            return "fail";
        }
        try {
            crawlTaskService.handleWorkflowCallback(tid, content, errorMessage);
            log.info("[DifyCrawlCallback] handled taskId={} contentLen={} hasErr={}",
                    tid, content == null ? 0 : content.length(), errorMessage != null && !errorMessage.trim().isEmpty());
            return "success";
        } catch (Exception e) {
            log.error("[DifyCrawlCallback] handle failed taskId={}", tid, e);
            return "fail";
        }
    }

}


