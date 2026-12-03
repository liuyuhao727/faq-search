package com.nlp.faq;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 中文 FAQ 检索问答系统入口。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FaqSearchApplication {

    public static void main(String[] args) {
        SpringApplication.run(FaqSearchApplication.class, args);
    }
}
