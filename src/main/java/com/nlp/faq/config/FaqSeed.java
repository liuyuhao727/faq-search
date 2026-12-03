package com.nlp.faq.config;

/**
 * 语料文件的行结构。
 */
public record FaqSeed(String code, String question, String answer, String category) {
}
