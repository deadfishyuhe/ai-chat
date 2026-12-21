package com.cjsq.chat.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * SSE 流式 / 非流式测试接口，用于验证流式与非流式是否都兼容。
 * 路径包含 sse/stream，已从统一 Filter 排除；响应为系统模拟输出，不调用第三方接口。
 */
@RestController
@RequestMapping("/app/sse")
public class SseTestController {

    private static final Logger log = LoggerFactory.getLogger(SseTestController.class);

    private static final String[] SIMULATE_LINES = {
            "这是第一段模拟输出。",
            "这是第二段模拟输出。",
            "这是第三段模拟输出。",
            "流式响应测试结束。"
    };

    /**
     * SSE 流式响应（GET）
     * 使用 SseEmitter 推送多段 data，每段间隔约 500ms，系统模拟输出。
     */
    @GetMapping(value = "/stream.do", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamGet(@RequestParam(value = "count", defaultValue = "4") int count) {
        int limit = Math.min(Math.max(count, 1), 20);
        SseEmitter emitter = new SseEmitter(60_000L);
        new Thread(() -> {
            try {
                for (int i = 0; i < limit; i++) {
                    String line = i < SIMULATE_LINES.length ? SIMULATE_LINES[i] : "模拟段落 " + (i + 1);
                    emitter.send(SseEmitter.event().name("message").data(line));
                    TimeUnit.MILLISECONDS.sleep(500);
                }
                emitter.send(SseEmitter.event().name("done").data("true"));
                emitter.complete();
            } catch (Exception e) {
                log.warn("[SSE] stream.do error", e);
                emitter.completeWithError(e);
            }
        }).start();
        return emitter;
    }

    /**
     * SSE 流式响应（POST，兼容表单/JSON 调用）
     * 同上，系统模拟多段输出。
     */
    @PostMapping(value = "/stream.do", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamPost(@RequestParam(value = "count", defaultValue = "4") int count) {
        return streamGet(count);
    }

    /**
     * 非流式一次性响应（GET）
     * 返回同一套模拟内容，但一次性返回，用于对比测试。
     */
    @GetMapping("/normal.do")
    public void normalGet(HttpServletResponse response,
                          @RequestParam(value = "count", defaultValue = "4") int count) throws IOException {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        int limit = Math.min(Math.max(count, 1), 20);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            String line = i < SIMULATE_LINES.length ? SIMULATE_LINES[i] : "模拟段落 " + (i + 1);
            if (i > 0) sb.append("\n");
            sb.append(line);
        }
        String json = "{\"errorCode\":\"000000\",\"msg\":\"\",\"data\":{\"text\":\"" + escapeJson(sb.toString()) + "\",\"count\":%d},\"timestamp\":%d,\"sign\":\"\"}";
        json = String.format(json, limit, System.currentTimeMillis());
        try (PrintWriter w = response.getWriter()) {
            w.write(json);
        }
    }

    /**
     * 非流式一次性响应（POST）
     */
    @PostMapping("/normal.do")
    public void normalPost(HttpServletResponse response,
                           @RequestParam(value = "count", defaultValue = "4") int count) throws IOException {
        normalGet(response, count);
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
