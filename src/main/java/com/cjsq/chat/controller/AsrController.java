package com.cjsq.chat.controller;

import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.dto.AsrTranscribeResultDTO;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.AsrTranscribeService;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 一句话识别：语音转文字。转写成功后前端将 text 填入 query 再调 /app/chat/send.do。
 * <p>
 * POST multipart：file 与 info.audioUrl/objectKey 二选一（同时有 file 时优先 file）。
 * <p>
 * 限制：时长 ≤60s、大小 ≤2MB（可配）；格式 pcm/wav/mp3/aac/amr/opus/speex（m4a 按 aac）。
 * wav/pcm 可本地预检时长，超 60s 返回 ASR105。
 */
@RestController
@RequestMapping("/app/asr")
public class AsrController {

    private static final Logger log = LoggerFactory.getLogger(AsrController.class);

    @Autowired
    private AsrTranscribeService asrTranscribeService;

    /**
     * 语音转文字。
     * <p>
     * 统一协议：timestamp/info/auth/sign；info 可选字段：audioUrl、objectKey、format、sampleRate、enableVad。
     */
    @PostMapping("/transcribe.do")
    public Result transcribe(HttpServletRequest request, Map<String, Object> map, String info,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }

        String audioUrl = MapUtils.getString(json, "audioUrl");
        String objectKey = MapUtils.getString(json, "objectKey");
        String format = MapUtils.getString(json, "format");
        Integer sampleRate = MapUtils.getInteger(json, "sampleRate");
        Boolean enableVad = null;
        if (json.containsKey("enableVad") && json.get("enableVad") != null) {
            Object v = json.get("enableVad");
            if (v instanceof Boolean) {
                enableVad = (Boolean) v;
            } else {
                enableVad = Boolean.parseBoolean(String.valueOf(v));
            }
        }

        try {
            String fileName = file != null ? file.getOriginalFilename() : null;
            long fileSize = file != null ? file.getSize() : -1L;
            log.info("[asr/transcribe] request fileName={} fileSize={} format={} sampleRate={} enableVad={} audioUrl={} objectKey={}",
                    fileName, fileSize, format, sampleRate, enableVad, audioUrl, objectKey);
            AsrTranscribeResultDTO data = asrTranscribeService.transcribe(file, audioUrl, objectKey, format,
                    sampleRate, enableVad);
            log.info("[asr/transcribe] ok fileName={} taskId={} textLen={} format={}",
                    fileName,
                    data != null ? data.getTaskId() : null,
                    data != null && data.getText() != null ? data.getText().length() : 0,
                    data != null ? data.getFormat() : null);
            return ResultUtil.success(data);
        } catch (BizException e) {
            String code = e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.ASR_SERVICE_ERROR;
            String fileName = file != null ? file.getOriginalFilename() : null;
            log.warn("[asr/transcribe] biz error fileName={} code={} msg={}", fileName, code, e.getMessage());
            return ResultUtil.error(code, e.getMessage());
        } catch (Exception e) {
            String fileName = file != null ? file.getOriginalFilename() : null;
            log.error("[asr/transcribe] unexpected error fileName={}", fileName, e);
            return ResultUtil.error(ExceptionConst.ASR_SERVICE_ERROR, "识别服务异常");
        }
    }
}
