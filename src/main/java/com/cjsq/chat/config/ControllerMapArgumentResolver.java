package com.cjsq.chat.config;

import java.util.Map;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import com.cjsq.chat.filter.UnifiedRequestFilter;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 确保 Controller 的 Map 参数中始终包含 _user（与 Filter 中设置的 ATTR_USER 一致），
 * 使所有接口都能统一通过 UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user") 获取当前用户。
 */
public class ControllerMapArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return Map.class.isAssignableFrom(parameter.getParameterType())
                && !parameter.hasParameterAnnotation(org.springframework.web.bind.annotation.RequestParam.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Map<String, Object> model = mavContainer.getModel();
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request != null) {
            Object user = request.getAttribute(UnifiedRequestFilter.ATTR_USER);
            if (user != null) {
                model.put("_user", user);
            }
        }
        return model;
    }
}
