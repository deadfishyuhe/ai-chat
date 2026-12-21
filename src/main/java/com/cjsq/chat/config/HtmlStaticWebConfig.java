package com.cjsq.chat.config;

import java.nio.file.Path;
import java.nio.file.Paths;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 静态 HTML 从 config/html 目录提供，不打包进 jar，方便修改。
 * 配置 config.html-path（默认 ./config/html/），与 config.path 同级。
 */
@Configuration
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HtmlStaticWebConfig implements WebMvcConfigurer {

    private static final Logger log = LoggerFactory.getLogger(HtmlStaticWebConfig.class);

    @Value("${config.html-path:./config/html/}")
    private String htmlPath;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String path = htmlPath != null ? htmlPath.trim() : "./config/html/";
        if (!path.endsWith("/")) {
            path += "/";
        }
        Path absPath = Paths.get(path).toAbsolutePath().normalize();
        String location = absPath.toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }
        log.info("[HtmlStatic] config.html-path={} -> {}", path, location);
        // 仅匹配根路径下的 *.html，不拦截 /app/** 等 API
        registry.addResourceHandler("/*.html")
                .addResourceLocations(location);
    }
}
