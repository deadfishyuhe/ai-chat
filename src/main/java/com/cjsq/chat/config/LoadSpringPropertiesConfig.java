package com.cjsq.chat.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * 启动时读取 config.path，写入 ChatConfigPathHolder，供 service 层加载 UserConfig.properties 等使用。
 */
@Component
public class LoadSpringPropertiesConfig {

    private static final Logger log = LoggerFactory.getLogger(LoadSpringPropertiesConfig.class);

    @Value("${config.path:}")
    private String configPath;

    @PostConstruct
    public void init() {
        String path = configPath == null ? "" : configPath.trim();
        ChatConfigPathHolder.configPath = path;
        log.info("config.path=[{}]", path.isEmpty() ? "(empty, load from resources)" : path);
    }
}
