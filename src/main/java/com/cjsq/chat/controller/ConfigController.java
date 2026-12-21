package com.cjsq.chat.controller;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.dto.ConfigListDataDTO;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ConfigService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 接口规范 3.1 获取配置信息
 * URL: /app/config/list.do
 * 参数：无（info 可为 {}）
 * 返回值：configList (JsonArray)，每项 itemKey、itemVal
 */
@RestController
@RequestMapping("/app/config")
public class ConfigController {

    private static final Logger log = LoggerFactory.getLogger(ConfigController.class);

    private final ConfigService configService;

    @Autowired
    public ConfigController(ConfigService configService) {
        this.configService = configService;
    }

    /**
     * 3.1 获取配置信息（统一封装：request, map, info）
     */
    @RequestMapping("/list.do")
    public Result list(HttpServletRequest request, Map<String, Object> map, String info) {
        log.info("[配置] list.do 获取配置列表");
        ConfigListDataDTO data = configService.getConfigList();
        return ResultUtil.success(data);
    }
    
}
