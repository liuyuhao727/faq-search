package com.nlp.faq.dto;

/**
 * 评测集单条：查询语句 + 标准答案（FAQ 编号）+ 标注类型。
 */
public record EvalCase(String query, String expected, String type) {
}
