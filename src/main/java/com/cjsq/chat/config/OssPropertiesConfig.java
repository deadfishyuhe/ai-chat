package com.cjsq.chat.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.cjsq.chat.commons.oss.OssProperties;
import com.cjsq.chat.utils.LoadOssConfigPropertiesUtils;

/**
 * 阿里云 OSS 配置，从 OssConfig.properties 读取参数（与 UserConfig 同目录、同加载方式）并注入 OssProperties Bean。
 */
@Configuration
public class OssPropertiesConfig {

    private static final Logger log = LoggerFactory.getLogger(OssPropertiesConfig.class);

    private static final String KEY_ENDPOINT = "OSS_ENDPOINT";
    private static final String KEY_ACCESS_KEY = "OSS_ACCESS_KEY";
    private static final String KEY_SECRET_KEY = "OSS_SECRET_KEY";
    private static final String KEY_BUCKET_NAME = "OSS_BUCKET_NAME";
    private static final String KEY_REGION = "OSS_REGION";
    private static final String KEY_PUBLIC_DOMAIN = "OSS_PUBLIC_DOMAIN";

    @Bean
    public OssProperties ossProperties() {
        OssProperties p = new OssProperties();
        p.setEndpoint(LoadOssConfigPropertiesUtils.get(KEY_ENDPOINT));
        p.setAccessKey(LoadOssConfigPropertiesUtils.get(KEY_ACCESS_KEY));
        p.setSecretKey(LoadOssConfigPropertiesUtils.get(KEY_SECRET_KEY));
        p.setBucketName(LoadOssConfigPropertiesUtils.get(KEY_BUCKET_NAME));
        p.setRegion(LoadOssConfigPropertiesUtils.get(KEY_REGION));
        p.setPublicDomain(LoadOssConfigPropertiesUtils.get(KEY_PUBLIC_DOMAIN));
        if (p.getAccessKey() == null || p.getAccessKey().isEmpty()) {
            log.warn("OSS_ACCESS_KEY 未配置或为空，请检查 OssConfig.properties（或 config.path 目录下的同名文件）是否包含有效的 OSS_ACCESS_KEY");
        }
        return p;
    }
}
