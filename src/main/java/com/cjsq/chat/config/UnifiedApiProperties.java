package com.cjsq.chat.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 非 SSE 接口统一请求/响应配置（1.4 通信报文规范）
 */
@Component
@ConfigurationProperties(prefix = "app.unified-api")
public class UnifiedApiProperties {

    /** 用于响应签名的 appKey，签名规范: timestamp=xxx&appKey */
    private String appKey = "default_app_key";
    /** 不进行统一报文校验的路径（包含即排除），如 sse、stream */
    private List<String> excludePaths = new ArrayList<>(List.of("sse", "stream"));
    /** 流水号前缀，用于 MDC frontSeq */
    private String logId = "CHAT";
    /** 慢接口阈值(ms)，超过则写入慢接口日志；0 表示不记录 */
    private long slowApiTimeLimit = 3000;
    /** info 默认长度上限 */
    private int defaultInfoMaxLen = 3000;
    /** info 长度上限 5000 的 API 白名单（URI 完全匹配） */
    private List<String> infoLen5000Apis = new ArrayList<>();
    /** info 长度上限 30000 的 API 白名单（URI 完全匹配） */
    private List<String> infoLen30000Apis = new ArrayList<>();
    
    /** info 长度上限 50000 的 API 白名单（URI 完全匹配） */
    private List<String> infoLen50000Apis = new ArrayList<>();
    
    /** info 长度上限 100000 的 API 白名单（URI 完全匹配） */
    private List<String> infoLen100000Apis = new ArrayList<>();

    public List<String> getInfoLen100000Apis() {
		return infoLen100000Apis;
	}

	public void setInfoLen100000Apis(List<String> infoLen100000Apis) {
		this.infoLen100000Apis = infoLen100000Apis;
	}

	public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey != null ? appKey : "default_app_key";
    }

    public List<String> getExcludePaths() {
        return excludePaths;
    }

    public void setExcludePaths(List<String> excludePaths) {
        this.excludePaths = excludePaths != null ? excludePaths : new ArrayList<>();
    }

    public String getLogId() {
        return logId;
    }

    public void setLogId(String logId) {
        this.logId = logId != null ? logId : "CHAT";
    }

    public long getSlowApiTimeLimit() {
        return slowApiTimeLimit;
    }

    public void setSlowApiTimeLimit(long slowApiTimeLimit) {
        this.slowApiTimeLimit = slowApiTimeLimit >= 0 ? slowApiTimeLimit : 0;
    }

    public int getDefaultInfoMaxLen() {
        return defaultInfoMaxLen;
    }

    public void setDefaultInfoMaxLen(int defaultInfoMaxLen) {
        this.defaultInfoMaxLen = defaultInfoMaxLen > 0 ? defaultInfoMaxLen : 3000;
    }

    public List<String> getInfoLen5000Apis() {
        return infoLen5000Apis;
    }

    public void setInfoLen5000Apis(List<String> infoLen5000Apis) {
        this.infoLen5000Apis = infoLen5000Apis != null ? infoLen5000Apis : new ArrayList<>();
    }

    public List<String> getInfoLen30000Apis() {
        return infoLen30000Apis;
    }

    public void setInfoLen30000Apis(List<String> infoLen30000Apis) {
        this.infoLen30000Apis = infoLen30000Apis != null ? infoLen30000Apis : new ArrayList<>();
    }
    
    public List<String> getInfoLen50000Apis() {
        return infoLen50000Apis;
    }

    public void setInfoLen50000Apis(List<String> infoLen50000Apis) {
        this.infoLen50000Apis = infoLen50000Apis != null ? infoLen50000Apis : new ArrayList<>();
    }
}
