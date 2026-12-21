package com.cjsq.chat.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 上传文件访问：/upload/** 映射到 app.upload.base-path 目录
 */
@Configuration
public class UploadWebConfig implements WebMvcConfigurer {

    private final UploadProperties uploadProperties;

    public UploadWebConfig(UploadProperties uploadProperties) {
        this.uploadProperties = uploadProperties;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String basePath = uploadProperties.getBasePath();
        Path path = Paths.get(basePath).toAbsolutePath().normalize();
        String location = path.toUri().toString();
        registry.addResourceHandler("/upload/**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/");
    }
}
