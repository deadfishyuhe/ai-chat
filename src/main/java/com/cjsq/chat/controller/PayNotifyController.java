package com.cjsq.chat.controller;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.apache.commons.codec.digest.DigestUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.service.ExpertSvcPayService;
import com.cjsq.chat.util.JSONUtils;

/**
 * cjsq-pay 业务异步通知（方案 A 分入口）。
 * 不走 App 统一验签；签名为 MD5("timestamp=" + timestamp + "&" + notifyKey).toUpperCase()。
 */
@RestController
@RequestMapping("/pay/notify")
public class PayNotifyController {

    private static final Logger log = LoggerFactory.getLogger(PayNotifyController.class);

    /** 订单 pay_channel：微信 APP */
    private static final int PAY_CHANNEL_WX_APP = 2;
    /** 订单 pay_channel：微信小程序 */
    private static final int PAY_CHANNEL_WX_MINI = 5;

    @Value("${app.expert-svc.notify-key:}")
    private String notifyKey;

    @Autowired
    private ExpertSvcPayService expertSvcPayService;

    /** 微信 APP 支付业务通知 */
    @PostMapping("/wxAppNotify.do")
    public void wxAppNotify(String timestamp, String info, String sign) {
        handle(timestamp, info, sign, PAY_CHANNEL_WX_APP, "wxAppNotify");
    }

    /** 微信小程序支付业务通知 */
    @PostMapping("/wxMiniNotify.do")
    public void wxMiniNotify(String timestamp, String info, String sign) {
        handle(timestamp, info, sign, PAY_CHANNEL_WX_MINI, "wxMiniNotify");
    }

    private void handle(String timestamp, String info, String sign, int expectedPayChannel, String scene) {
        log.info("[payNotify] {} begin", scene);
        try {
            if (!verifySign(timestamp, sign)) {
                log.error("[payNotify] {} sign invalid", scene);
                return;
            }
            if (StringUtil.trimToEmpty(info).isEmpty()) {
                log.error("[payNotify] {} info empty", scene);
                return;
            }
            Map<String, Object> json = JSONUtils.json2Map(info);
            expertSvcPayService.handleWxPayNotify(json, expectedPayChannel);
        } catch (Exception e) {
            log.error("[payNotify] {} error", scene, e);
        }
    }

    private boolean verifySign(String timestamp, String sign) {
        if (StringUtil.trimToEmpty(notifyKey).isEmpty()) {
            log.error("[payNotify] notify-key not configured");
            return false;
        }
        if (StringUtil.trimToEmpty(timestamp).isEmpty() || StringUtil.trimToEmpty(sign).isEmpty()) {
            return false;
        }
        String raw = "timestamp=" + timestamp.trim() + "&" + notifyKey;
        String expect = DigestUtils.md5Hex(raw.getBytes(StandardCharsets.UTF_8)).toUpperCase();
        return expect.equalsIgnoreCase(sign.trim());
    }
}
