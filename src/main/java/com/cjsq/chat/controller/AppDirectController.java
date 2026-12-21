package com.cjsq.chat.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.utils.LoadSysProperties;


@RestController
@RequestMapping("/app/direct")
public class AppDirectController {

    private static final Logger log = LoggerFactory.getLogger(AppDirectController.class);

    @PostMapping("/getAiUrl.ac")
    public String getAiUrl() {
            log.warn("getAiUrl");
         
        return LoadSysProperties.get("appAiUrl");
    }

}
