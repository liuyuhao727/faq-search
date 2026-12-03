package com.nlp.faq.dto;

/**
 * 登录请求体。
 */
public record LoginRequest(String username, String password, String redirect) {
}
