package com.zhaofeng.einvoice.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class EinvoicePlatformApplication {

    public static void main(String[] args) {
        // 明确兜底关闭 Spring Boot debug，避免宿主环境中的 DEBUG 变量误触发调试模式。
        System.setProperty("debug", "false");
        SpringApplication.run(EinvoicePlatformApplication.class, args);
    }
}

