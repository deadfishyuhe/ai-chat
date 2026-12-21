package com.cjsq.chat.controller.internal;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.service.ExpertSvcAftersaleService;
import com.cjsq.chat.service.ExpertSvcWalletService;

/**
 * 专家服务包内部接口（管理端转发）。不走 App 统一验签，响应为 success/message/data。
 */
@RestController
@RequestMapping("/internal/expertService")
public class ExpertSvcInternalController {

    @Value("${app.expert-svc.internal-api-key:}")
    private String internalApiKey;

    @Autowired
    private ExpertSvcAftersaleService expertSvcAftersaleService;
    @Autowired
    private ExpertSvcWalletService expertSvcWalletService;

    @PostMapping("/aftersaleApprove.do")
    public Map<String, Object> aftersaleApprove(@RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody(required = false) Map<String, Object> body) {
        return invoke(key, body, () -> expertSvcAftersaleService.aftersaleApprove(body));
    }

    @PostMapping("/aftersaleReject.do")
    public Map<String, Object> aftersaleReject(@RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody(required = false) Map<String, Object> body) {
        return invoke(key, body, () -> expertSvcAftersaleService.aftersaleReject(body));
    }

    @PostMapping("/refundRequeue.do")
    public Map<String, Object> refundRequeue(@RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody(required = false) Map<String, Object> body) {
        return invoke(key, body, () -> expertSvcAftersaleService.refundRequeue(body));
    }

    @PostMapping("/withdrawUpdateBank.do")
    public Map<String, Object> withdrawUpdateBank(@RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody(required = false) Map<String, Object> body) {
        return invoke(key, body, () -> expertSvcWalletService.withdrawUpdateBank(body));
    }

    @PostMapping("/withdrawSubmit.do")
    public Map<String, Object> withdrawSubmit(@RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody(required = false) Map<String, Object> body) {
        return invoke(key, body, () -> expertSvcWalletService.withdrawSubmit(body));
    }

    @PostMapping("/withdrawMarkSuccess.do")
    public Map<String, Object> withdrawMarkSuccess(@RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody(required = false) Map<String, Object> body) {
        return invoke(key, body, () -> expertSvcWalletService.withdrawMarkSuccess(body));
    }

    private Map<String, Object> invoke(String key, Map<String, Object> body, InternalAction action) {
        if (!checkKey(key)) {
            return fail("内部鉴权失败");
        }
        if (body == null) {
            body = new LinkedHashMap<>();
        }
        try {
            Map<String, Object> data = action.run();
            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("message", "");
            resp.put("data", data != null ? data : new LinkedHashMap<>());
            return resp;
        } catch (BizException e) {
            return fail(e.getMessage());
        } catch (Exception e) {
            return fail("系统异常");
        }
    }

    private boolean checkKey(String key) {
        String expected = StringUtil.trimToEmpty(internalApiKey);
        if (expected.isEmpty()) {
            return false;
        }
        return expected.equals(StringUtil.trimToEmpty(key));
    }

    private static Map<String, Object> fail(String message) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", false);
        resp.put("message", message != null ? message : "失败");
        return resp;
    }

    @FunctionalInterface
    private interface InternalAction {
        Map<String, Object> run();
    }
}
