package com.cjsq.chat.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.lang.Nullable;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.cjsq.chat.filter.DifyCallbackAuthFilter;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.service.LoginTokenValidator;
import com.cjsq.chat.service.VersionCheckService;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 统一请求 Filter 注册；并注册 ControllerMapArgumentResolver 使 Map 参数统一含 _user。
 */
@Configuration
public class UnifiedApiWebConfig implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(0, new ControllerMapArgumentResolver());
    }

    @Bean
    public FilterRegistrationBean<UnifiedRequestFilter> unifiedRequestFilterRegistration(
            ObjectMapper objectMapper,
            UnifiedApiProperties unifiedApiProperties,
            VersionCheckService versionCheckService,
            LoginTokenValidator loginTokenValidator,
            @Autowired(required = false) @Nullable MultipartResolver multipartResolver) {
        FilterRegistrationBean<UnifiedRequestFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new UnifiedRequestFilter(objectMapper, unifiedApiProperties, versionCheckService,
                multipartResolver, loginTokenValidator));
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    /**
     * Dify 回调专用拦截器：只校验 Bearer，不做 unified-api 的 info/auth/sign 校验。
     */
    @Bean
    public FilterRegistrationBean<DifyCallbackAuthFilter> difyCallbackAuthFilterRegistration(UnifiedApiProperties unifiedApiProperties) {
        FilterRegistrationBean<DifyCallbackAuthFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new DifyCallbackAuthFilter(unifiedApiProperties));
        registration.addUrlPatterns("/app/dify/*");
        // 放在 UnifiedRequestFilter 之后或之前均可，此处略低优先级
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }
}
