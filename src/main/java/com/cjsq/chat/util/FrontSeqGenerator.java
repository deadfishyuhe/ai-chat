package com.cjsq.chat.util;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 请求唯一流水号生成器，用于日志追踪
 */
public final class FrontSeqGenerator {

    private static final AtomicInteger SEQ = new AtomicInteger(0);

    private FrontSeqGenerator() {
    }

    /**
     * 生成流水号：prefix + 时间戳(13) + 4位序列 + UUID 后 8 位，便于定位
     *
     * @param logId 前缀，如 LOG_ID 配置，可为空
     * @return 唯一流水号
     */
    public static String generateFrontSeq(String logId) {
        String prefix = (logId != null && !logId.isEmpty()) ? logId : "CHAT";
        long ts = System.currentTimeMillis();
        int n = SEQ.incrementAndGet() & 0xFFFF;
        String u = UUID.randomUUID().toString().replace("-", "").substring(24);
        return prefix + ts + String.format("%04d", n) + u;
    }
}
