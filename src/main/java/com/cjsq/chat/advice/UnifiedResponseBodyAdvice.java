package com.cjsq.chat.advice;

import com.cjsq.chat.config.UnifiedApiProperties;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.UnifiedResponse;
import com.cjsq.chat.message.UnifiedResponseSignUtil;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 非 SSE 接口统一响应包装（1.4 响应内容结构）
 * 将 Controller 返回的 Result 转为 UnifiedResponse，补充 timestamp、sign
 */
@RestControllerAdvice(basePackages = "com.cjsq.chat.controller")
public class UnifiedResponseBodyAdvice implements ResponseBodyAdvice<Object> {

    private final UnifiedApiProperties unifiedApiProperties;

    public UnifiedResponseBodyAdvice(UnifiedApiProperties unifiedApiProperties) {
        this.unifiedApiProperties = unifiedApiProperties;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return Result.class.isAssignableFrom(returnType.getParameterType());
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (!(body instanceof Result result)) {
            return body;
        }
        String timestamp = String.valueOf(System.currentTimeMillis());
        String sign = UnifiedResponseSignUtil.sign(timestamp, unifiedApiProperties.getAppKey());
        UnifiedResponse unifiedResponse=new UnifiedResponse();
        unifiedResponse.setData(result.getData());
        unifiedResponse.setErrorCode(result.getErrorCode() != null ? result.getErrorCode() : "000000");
        unifiedResponse.setMsg(result.getMsg() != null ? result.getMsg() : "");
        unifiedResponse.setSign(sign);
        unifiedResponse.setTimestamp(timestamp);
        return unifiedResponse;
    }
}
