package com.cjsq.chat;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * AI 智库/聊天服务启动类
 */
@SpringBootApplication(scanBasePackages = "com.cjsq.chat")
@MapperScan("com.cjsq.chat.dao")
public class AiChatApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiChatApplication.class, args);
    }
}
