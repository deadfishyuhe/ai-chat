package com.cjsq.chat.controller;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.redis.RedisUtils;
import com.cjsq.chat.commons.utils.JsonUtils;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.constant.RedisKeyConstants;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.ExpandInfoDTO;
import com.cjsq.chat.message.SseChatData;
import com.cjsq.chat.message.SseChatResponse;
import com.cjsq.chat.service.DifyChatService;
import com.cjsq.chat.service.DifyNodeFinishedAsyncService;
import com.cjsq.chat.service.UserConversationService;
import com.cjsq.chat.structured.ClarifyClientCompat;
import com.cjsq.chat.structured.DifyRunAccumulatorFactory;
import com.cjsq.chat.structured.StructuredMessageAssembler;
import com.cjsq.chat.structured.StructuredMessageDTO;
import com.cjsq.chat.structured.StructuredTurnResponseDTO;
import com.cjsq.chat.structured.accumulate.DifyRunAccumulator;
import com.cjsq.chat.structured.stream.ClarifySummaryStreamGate;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Dify 聊天接口：SSE 流式响应，无文件上传。
 * <p>
 * 事件：message（流式 content；新版 App 澄清摘要截断）→ done（endFlag=1；非 text 时 expandInfo 单对象）。
 * 低于 {@code structured.chat.clarify-form-min-version} 的 App：全文流式、不挂澄清/深化 expandInfo。
 */
@RestController
@RequestMapping("/app/chat")
public class DifyChatController {

    private static final Logger log = LoggerFactory.getLogger(DifyChatController.class);

    /** 与 Nginx proxy_read_timeout 等长连接配置对齐：1 小时（毫秒） */
    private static final long SSE_TIMEOUT_MS = 3_600_000L;

    @Autowired
    private DifyNodeFinishedAsyncService difyNodeFinishedAsyncService;

    @Autowired
    private DifyChatService difyChatService;

    @Autowired
    private UserConversationService userConversationService;

    @Autowired
    private DifyRunAccumulatorFactory difyRunAccumulatorFactory;

    @Autowired
    private StructuredMessageAssembler structuredMessageAssembler;

    @Autowired
    private ClarifyClientCompat clarifyClientCompat;

    /** 为 true 时不推送流式分片（无打字机；结束时用 fallback 补一条完整正文） */
    @Value("${structured.chat.suppress-stream-chunks:false}")
    private boolean suppressStreamChunks;

    /** SSE 响应内容日志最大长度（字符） */
    @Value("${structured.chat.sse-log-content-max:500}")
    private int sseLogContentMax;

    @Autowired(required = false)
    private RedisUtils redisUtils;

    @Autowired
    @Qualifier("chatStreamExecutor")
    private Executor chatStreamExecutor;

    /**
     * 流式聊天：POST 请求，返回 text/event-stream。
     * <p>
     * 参数（info JSON）：conversationId(R)，query(R)。
     *
     * @return SSE 流：message（流式）→ done
     */
    @PostMapping(value = "/send.do", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo user = (UserInfo) MapUtils.getObject(map, "_user");
        if (user == null) {
            user = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (user == null || user.getUid() == null) {
            throw new BizException(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        final UserInfo userInfo = user;

        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            throw new BizException(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer conversationId = MapUtils.getInteger(json, "conversationId");
        String query = MapUtils.getString(json, "query");
        if (conversationId == null) {
            throw new BizException(ExceptionConst.BIZ_PARAM_IS_EMPTY, "conversationId 不能为空");
        }
        if (query == null || query.trim().isEmpty()) {
            throw new BizException(ExceptionConst.BIZ_PARAM_IS_EMPTY, "query 不能为空");
        }

        log.info("[DifyChat] stream start conversationId={} uid={} query={}", conversationId, userInfo.getUid(),
                query.length() > 50 ? query.substring(0, 50) + "..." : query);

        final boolean supportClarifyForm = clarifyClientCompat.supportsClarifyForm(userInfo);
        log.info("[DifyChat] clarifyForm support={} clientFlag={} appVersion={}", supportClarifyForm,
                userInfo.getClientFlag(), userInfo.getAppVersion());

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitter.onCompletion(() -> log.info("[DifyChat] SSE completed conversationId={}", conversationId));
        emitter.onTimeout(() -> log.warn("[DifyChat] SSE timeout conversationId={}", conversationId));
        emitter.onError(e -> log.error("[DifyChat] SSE error conversationId={}", conversationId, e));

        final int[] chunkCount = { 0 };
        final boolean[] errored = { false };
        final String[] lastMessageId = { null };
        final String[] lastTaskId = { null };
        final DifyRunAccumulator[] runAccumulator = { null };
        final boolean[] hasNonTextMessages = { false };
        final ClarifySummaryStreamGate summaryGate = supportClarifyForm ? new ClarifySummaryStreamGate() : null;
        final String frontSeq = MDC.get("frontSeq");
        final DateTimeFormatter timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .withZone(ZoneId.systemDefault());

        chatStreamExecutor.execute(() -> {
            if (frontSeq != null && !frontSeq.isEmpty()) {
                MDC.put("frontSeq", frontSeq);
            }
            try {
                difyChatService.streamChat(
                        conversationId,
                        query.trim(),
                        userInfo.getUid(),
                        line -> {
                            if (errored[0]) {
                                return;
                            }
                            try {
                                handleDifyLine(line, conversationId, emitter, timeFmt, chunkCount, errored,
                                        lastMessageId, lastTaskId, runAccumulator, frontSeq, summaryGate);
                            } catch (Exception e) {
                                log.debug("[DifyChat] skip non-JSON line");
                            }
                        });

                if (!errored[0] && chunkCount[0] == 0) {
                    emitFallbackStreamChunk(emitter, runAccumulator[0], conversationId, timeFmt, lastTaskId[0],
                            chunkCount, supportClarifyForm);
                }

                if (!errored[0] && !suppressStreamChunks && summaryGate != null) {
                    String rest = summaryGate.flush();
                    if (!StringUtil.isNullOrEmpty(rest)) {
                        Map<String, Object> fake = Collections.emptyMap();
                        emitStreamChunk(emitter, conversationId, rest, lastTaskId[0], fake, timeFmt, chunkCount);
                    }
                }

                if (!errored[0]) {
                    SseChatData doneData = new SseChatData();
                    doneData.setConversationId(conversationId);
                    doneData.setTaskId(lastTaskId[0]);
                    doneData.setTime(timeFmt.format(Instant.now()));
                    doneData.setEndFlag(1);
                    doneData.setDocuments(loadDocumentsByMsgId(lastMessageId[0]));
                    attachNonTextMessages(doneData, runAccumulator[0], conversationId, hasNonTextMessages,
                            supportClarifyForm);
                    sendSseEvent(emitter, conversationId, "done", SseChatResponse.success(doneData), null);
                    emitter.complete();
                }

                log.info("[DifyChat] stream done conversationId={} chunks={} hasNonTextMessages={} triggeredAnswerNodeIds={}",
                        conversationId, chunkCount[0], hasNonTextMessages[0],
                        runAccumulator[0] != null ? runAccumulator[0].getTriggeredAnswerNodeIds() : Collections.emptyList());

                if (!errored[0] && (chunkCount[0] > 0 || hasNonTextMessages[0])) {
                    try {
                        userConversationService.tryNotifyExpertShareOpenIfPending(conversationId, true);
                    } catch (Exception notifyEx) {
                        log.warn("[DifyChat] try share notify failed conversationId={}", conversationId, notifyEx);
                    }
                }
            } catch (BizException e) {
                log.warn("[DifyChat] stream BizException conversationId={} msg={}", conversationId, e.getMessage());
                try {
                    sendSseEvent(emitter, conversationId, "done",
                            SseChatResponse.error("100099", e.getMessage()), null);
                } catch (IOException ignored) {
                }
                emitter.completeWithError(e);
            } catch (Exception e) {
                log.error("[DifyChat] stream failed conversationId={}", conversationId, e);
                try {
                    sendSseEvent(emitter, conversationId, "done", SseChatResponse.error("100099",
                            e.getMessage() != null ? e.getMessage() : "服务异常"), null);
                } catch (IOException ignored) {
                }
                emitter.completeWithError(e);
            } finally {
                if (frontSeq != null && !frontSeq.isEmpty()) {
                    MDC.remove("frontSeq");
                }
            }
        });

        return emitter;
    }

    private void handleDifyLine(String line, Integer conversationId, SseEmitter emitter,
            DateTimeFormatter timeFmt, int[] chunkCount, boolean[] errored, String[] lastMessageId,
            String[] lastTaskId, DifyRunAccumulator[] runAccumulator, String frontSeq,
            ClarifySummaryStreamGate summaryGate)
            throws IOException {

        String raw = (line != null && line.startsWith("data: ")) ? line.substring(6).trim()
                : (line != null ? line.trim() : "");
        if (raw.isEmpty() || (!raw.startsWith("{") && !raw.startsWith("["))) {
            return;
        }

        Map<String, Object> obj = JSONUtils.json2Map(raw);
        String event = MapUtils.getString(obj, "event");
        String msgId = MapUtils.getString(obj, "message_id");
        String taskId = MapUtils.getString(obj, "task_id");
        if (!StringUtil.isNullOrEmpty(msgId)) {
            lastMessageId[0] = msgId;
        }
        if (!StringUtil.isNullOrEmpty(taskId)) {
            lastTaskId[0] = taskId;
        }

        ensureRunAccumulator(runAccumulator, conversationId, lastTaskId[0], lastMessageId[0]);

        if ("message".equals(event) || "agent_message".equals(event) || "message_end".equals(event)) {
            if (taskId != null && !taskId.isEmpty() && redisUtils != null) {
                String stopKey = RedisKeyConstants.creatKey("messagestop_", taskId);
                if (Boolean.TRUE.equals(redisUtils.exists(stopKey))) {
                    errored[0] = true;
                    sendSseEvent(emitter, conversationId, "done", SseChatResponse.success(null), null);
                    emitter.complete();
                    return;
                }
            }

            String answer = MapUtils.getString(obj, "answer");
            if (runAccumulator[0] != null && answer != null && !answer.isEmpty()) {
                runAccumulator[0].appendAnswer(answer);
            }

            if (answer != null && !answer.isEmpty()) {
                if (!suppressStreamChunks) {
                    String toEmit = summaryGate != null ? summaryGate.accept(answer) : answer;
                    if (!StringUtil.isNullOrEmpty(toEmit)) {
                        emitStreamChunk(emitter, conversationId, toEmit, taskId, obj, timeFmt, chunkCount);
                    }
                }
            }
            return;
        }

        if ("node_finished".equals(event)) {
            log.debug("[DifyChat] node_finished conversationId={}", conversationId);
            JsonNode jsonNode = JSONUtils.getJsonNode(raw);
            JsonNode dataJsonNode = jsonNode != null ? jsonNode.get("data") : null;
            if (dataJsonNode != null) {
                collectNodeFinished(runAccumulator[0], dataJsonNode);
                String nodeType = JSONUtils.getString(dataJsonNode, "node_type", "");
                if ("answer".equalsIgnoreCase(StringUtil.trimToEmpty(nodeType)) && summaryGate != null) {
                    if (!suppressStreamChunks) {
                        String rest = summaryGate.flush();
                        if (!StringUtil.isNullOrEmpty(rest)) {
                            emitStreamChunk(emitter, conversationId, rest, taskId, obj, timeFmt, chunkCount);
                        }
                    }
                    summaryGate.reset();
                }
                handleDatasetRetrieveNode(dataJsonNode, frontSeq, conversationId, msgId);
            }
        }
    }

    private void ensureRunAccumulator(DifyRunAccumulator[] holder, Integer conversationId, String taskId,
            String messageId) {
        if (holder[0] != null) {
            if (!StringUtil.isNullOrEmpty(taskId) || !StringUtil.isNullOrEmpty(messageId)) {
                holder[0].bindTask(
                        StringUtil.isNullOrEmpty(taskId) ? holder[0].getTaskId() : taskId,
                        StringUtil.isNullOrEmpty(messageId) ? holder[0].getMessageId() : messageId);
            }
            return;
        }
        holder[0] = difyRunAccumulatorFactory.create(conversationId, taskId, messageId);
    }

    private void collectNodeFinished(DifyRunAccumulator accumulator, JsonNode dataJsonNode) {
        if (accumulator == null) {
            return;
        }
        String nodeId = resolveNodeId(dataJsonNode);
        if (StringUtil.isNullOrEmpty(nodeId)) {
            return;
        }
        String executionId = resolveExecutionId(dataJsonNode);
        String title = JSONUtils.getString(dataJsonNode, "title", "");
        String nodeType = JSONUtils.getString(dataJsonNode, "node_type", "");
        Map<String, Object> outputs = parseOutputs(dataJsonNode.get("outputs"));
        log.debug("[DifyChat] node_finished workflowNodeId={} executionId={} title={} nodeType={}",
                nodeId, executionId, title, nodeType);
        accumulator.onNodeFinished(nodeId, title, nodeType, outputs);
    }

    /**
     * 解析工作流画布节点 ID（规则表 answerNodeId 对齐此字段）。
     * <p>
     * Dify node_finished：{@code node_id} = 画布节点 ID（如 1774851021884）；
     * {@code id} = 单次执行记录 UUID（如 2c408eaa-...），不可用于规则匹配。
     */
    private static String resolveNodeId(JsonNode dataJsonNode) {
        String nodeId = JSONUtils.getString(dataJsonNode, "node_id");
        if (StringUtil.isNullOrEmpty(nodeId)) {
            nodeId = JSONUtils.getString(dataJsonNode, "id");
        }
        return nodeId;
    }

    private static String resolveExecutionId(JsonNode dataJsonNode) {
        return JSONUtils.getString(dataJsonNode, "id");
    }

    private static Map<String, Object> parseOutputs(JsonNode outputsNode) {
        if (outputsNode == null || outputsNode.isNull()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> map = JsonUtils.toMap(outputsNode.toString());
            return map != null ? map : Collections.emptyMap();
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private void handleDatasetRetrieveNode(JsonNode dataJsonNode, String frontSeq, Integer conversationId,
            String msgId) {
        String nodeType = JSONUtils.getString(dataJsonNode, "node_type", "");
        if (!"http-request".equals(nodeType)) {
            return;
        }
        String title = JSONUtils.getString(dataJsonNode, "title", "");
        if (!title.equalsIgnoreCase("datasetretrieve")) {
            return;
        }
        JsonNode outputsJsonNode = dataJsonNode.get("outputs");
        if (outputsJsonNode == null) {
            return;
        }
        String statusCode = JSONUtils.getString(outputsJsonNode, "status_code", "");
        if (StringUtil.isNullOrEmpty(statusCode) || !"200".equals(statusCode)) {
            return;
        }
        String bodyString = JSONUtils.getString(outputsJsonNode, "body", "");
        difyNodeFinishedAsyncService.processDatasetRetrieve(frontSeq, bodyString, conversationId, msgId);
    }

    /**
     * 仅将非 text（form/card/status）挂到 done.expandInfo；text 不进 expandInfo，由流式 content 展示。
     * 旧版 App：跳过澄清/深化表单。
     */
    private void attachNonTextMessages(SseChatData doneData, DifyRunAccumulator accumulator, Integer conversationId,
            boolean[] hasNonTextMessages, boolean supportClarifyForm) {
        if (accumulator == null) {
            return;
        }
        StructuredTurnResponseDTO assembled = structuredMessageAssembler.assemble(accumulator);
        List<StructuredMessageDTO> sourceMessages = assembled.getMessages();
        if (sourceMessages == null || sourceMessages.isEmpty()) {
            log.info("[DifyChat] done expandInfo skipped conversationId={} triggeredAnswerNodeIds={}",
                    conversationId, accumulator.getTriggeredAnswerNodeIds());
            return;
        }

        StructuredMessageDTO primary = null;
        for (int i = sourceMessages.size() - 1; i >= 0; i--) {
            StructuredMessageDTO candidate = sourceMessages.get(i);
            if (candidate == null) {
                continue;
            }
            String type = StringUtil.trimToEmpty(candidate.getMessageType());
            if ("form".equals(type) || "card".equals(type) || "status".equals(type)) {
                if ("form".equals(type) && isClarifyLikeForm(candidate)) {
                    if (!supportClarifyForm) {
                        log.info(
                                "[DifyChat] skip clarify/deepen form for legacy client conversationId={} answerNodeId={}",
                                conversationId, candidate.getWorkflowNodeId());
                        continue;
                    }
                    if (isEmptyClarifyLikeForm(candidate)) {
                        log.info(
                                "[DifyChat] skip empty clarify/deepen form expandInfo conversationId={} answerNodeId={}",
                                conversationId, candidate.getWorkflowNodeId());
                        continue;
                    }
                }
                primary = candidate;
                break;
            }
        }
        if (primary == null) {
            log.info("[DifyChat] done expandInfo skipped (text only) conversationId={} triggeredAnswerNodeIds={}",
                    conversationId, accumulator.getTriggeredAnswerNodeIds());
            return;
        }

        doneData.setAnswerNodeId(primary.getWorkflowNodeId());
        doneData.setExpandInfo(ExpandInfoDTO.from(primary));
        hasNonTextMessages[0] = true;
        log.info(
                "[DifyChat] done expandInfo attached conversationId={} answerNodeId={} messageType={} stage={} parserId={}",
                conversationId, primary.getWorkflowNodeId(), primary.getMessageType(), primary.getStage(),
                primary.getParserId());
    }

    private static boolean isClarifyLikeForm(StructuredMessageDTO candidate) {
        if (candidate.getPayload() == null) {
            return false;
        }
        Object formType = candidate.getPayload().get("formType");
        String ft = formType != null ? String.valueOf(formType) : "";
        return "requirement_clarify".equals(ft) || "requirement_deepen".equals(ft);
    }

    /** 澄清/深化表单无 fields 时不挂 expandInfo。 */
    @SuppressWarnings("unchecked")
    private static boolean isEmptyClarifyLikeForm(StructuredMessageDTO candidate) {
        if (!isClarifyLikeForm(candidate)) {
            return false;
        }
        Object fieldsObj = candidate.getPayload().get("fields");
        if (!(fieldsObj instanceof List)) {
            return true;
        }
        return ((List<?>) fieldsObj).isEmpty();
    }

    private void emitStreamChunk(SseEmitter emitter, Integer conversationId, String content, String taskId,
            Map<String, Object> difyEvent, DateTimeFormatter timeFmt, int[] chunkCount) throws IOException {
        SseChatData data = new SseChatData();
        data.setConversationId(conversationId);
        data.setContent(content);
        data.setEndFlag(0);
        data.setTaskId(taskId);
        Object createdAt = difyEvent.get("created_at");
        if (createdAt instanceof Number) {
            data.setTime(timeFmt.format(Instant.ofEpochSecond(((Number) createdAt).longValue())));
        } else {
            data.setTime(timeFmt.format(Instant.now()));
        }
        sendSseEvent(emitter, conversationId, null, SseChatResponse.success(data), chunkCount);
        chunkCount[0]++;
    }

    /** 未命中 structured 时，补一条文本分片给仅监听 onmessage 的老客户端 */
    private void emitFallbackStreamChunk(SseEmitter emitter, DifyRunAccumulator accumulator, Integer conversationId,
            DateTimeFormatter timeFmt, String taskId, int[] chunkCount, boolean supportClarifyForm) throws IOException {
        if (accumulator == null) {
            return;
        }
        String fullAnswer = accumulator.getFullAnswer();
        if (StringUtil.isNullOrEmpty(fullAnswer)) {
            return;
        }
        String toEmit;
        if (!supportClarifyForm) {
            toEmit = fullAnswer;
        } else {
            toEmit = ClarifySummaryStreamGate.summaryOnly(fullAnswer);
            if (StringUtil.isNullOrEmpty(toEmit)) {
                // 非澄清格式：整段下发；澄清但无摘要前缀：不下发问题段
                if (ClarifySummaryStreamGate.findQuestionBoundary(fullAnswer) >= 0
                        || fullAnswer.contains("已明确") || fullAnswer.contains("仍需确认")) {
                    return;
                }
                toEmit = fullAnswer;
            }
        }
        SseChatData data = new SseChatData();
        data.setConversationId(conversationId);
        data.setContent(toEmit);
        data.setEndFlag(0);
        data.setTaskId(taskId);
        data.setTime(timeFmt.format(Instant.now()));
        sendSseEvent(emitter, conversationId, null, SseChatResponse.success(data), chunkCount);
        chunkCount[0]++;
        log.info("[DifyChat] fallback stream chunk conversationId={} supportClarifyForm={}", conversationId,
                supportClarifyForm);
    }

    private void sendSseEvent(SseEmitter emitter, Integer conversationId, String eventName,
            SseChatResponse response, int[] chunkCount) throws IOException {
        logSseOut(conversationId, eventName, response, chunkCount);
        String body = JsonUtils.toJson(response);
        if (StringUtil.isNullOrEmpty(eventName)) {
            emitter.send(SseEmitter.event().data(body));
        } else {
            emitter.send(SseEmitter.event().name(eventName).data(body));
        }
    }

    private void logSseOut(Integer conversationId, String eventName, SseChatResponse response, int[] chunkCount) {
        String event = StringUtil.isNullOrEmpty(eventName) ? "message" : eventName;
        if (response == null) {
            log.info("[DifyChat] SSE out conversationId={} event={} response=null", conversationId, event);
            return;
        }
        if (!"000000".equals(response.getErrorCode())) {
            log.info("[DifyChat] SSE out conversationId={} event={} errorCode={} msg={}",
                    conversationId, event, response.getErrorCode(), response.getMsg());
            return;
        }
        SseChatData data = response.getData();
        if (data == null) {
            log.info("[DifyChat] SSE out conversationId={} event={} data=null", conversationId, event);
            return;
        }
        String content = data.getContent() != null ? data.getContent() : "";
        Integer chunkIndex = null;
        if ("message".equals(event) && chunkCount != null) {
            chunkIndex = chunkCount[0] + 1;
        }
        String expandInfoSummary = "";
        if (data.getExpandInfo() != null) {
            expandInfoSummary = truncateForLog(JsonUtils.toJson(data.getExpandInfo()), sseLogContentMax * 4);
        }
        int docCount = data.getDocuments() != null ? data.getDocuments().size() : 0;
        log.info(
                "[DifyChat] SSE out conversationId={} event={} taskId={} endFlag={} chunkIndex={} answerNodeId={} contentLen={} content={} documentCount={} expandInfo={}",
                conversationId, event, data.getTaskId(), data.getEndFlag(), chunkIndex, data.getAnswerNodeId(),
                content.length(), truncateForLog(content, sseLogContentMax), docCount, expandInfoSummary);
    }

    private static String truncateForLog(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (maxLen <= 0 || text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen) + "...(truncated," + text.length() + " chars)";
    }

    private List<com.cjsq.chat.dto.RefDocumentResDTO> loadDocumentsByMsgId(String messageId) {
        if (redisUtils == null || StringUtil.isNullOrEmpty(messageId)) {
            return new ArrayList<>();
        }
        String cacheKey = RedisKeyConstants.creatKey("message_refdoc_", messageId);
        Object cacheValue = redisUtils.get(cacheKey);
        if (cacheValue != null) {
            String json = cacheValue.toString();
            try {
                List<com.cjsq.chat.dto.RefDocumentResDTO> list = JsonUtils.fromJson(
                        json, new TypeReference<List<com.cjsq.chat.dto.RefDocumentResDTO>>() {
                        });
                return list != null ? list : new ArrayList<>();
            } catch (Exception e) {
                log.warn("[DifyChat] parse message docs cache failed, messageId={}", messageId, e);
                return new ArrayList<>();
            }
        }
        return new ArrayList<>();
    }
}
