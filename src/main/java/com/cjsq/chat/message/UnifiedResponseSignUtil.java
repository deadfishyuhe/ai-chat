package com.cjsq.chat.message;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 响应签名工具（1.4 签名规范：MD5，待签名字符串 timestamp=xxx&appKey，结果转大写）
 */
public final class UnifiedResponseSignUtil {

    private static final String MD5 = "MD5";

    /**
     * 生成签名：MD5(timestamp + "&" + appKey).toUpperCase()
     */
    public static String sign(String timestamp, String appKey) {
        String toSign = "timestamp=" + timestamp + "&appKey=" + (appKey != null ? appKey : "");
        try {
            MessageDigest md = MessageDigest.getInstance(MD5);
            byte[] bytes = md.digest(toSign.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02X", b & 0xff));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return "";
        }
    }
}
