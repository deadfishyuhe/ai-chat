package com.cjsq.chat.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 慢接口专用日志，输出到单独文件（按天滚动）
 */
public final class SlowApiLogger {

    private static final Logger slowApiLog = LoggerFactory.getLogger("slowApi");

    private SlowApiLogger() {
    }

    public static void log(String frontSeq, String tranCode, String apiName, long reqTimeMs) {
        slowApiLog.info(slowApiFormatMessage(frontSeq, tranCode, apiName, reqTimeMs));
    }

    public static String slowApiFormatMessage(String frontSeq, String tranCode, String apiName, long reqTimeMs) {
        return String.format("frontSeq=%s | tranCode=%s | apiName=%s | reqTime=%d ms",
                frontSeq != null ? frontSeq : "",
                tranCode != null ? tranCode : "",
                apiName != null ? apiName : "",
                reqTimeMs);
    }
}
