package com.nlp.faq.search;

import java.util.List;

/**
 * 检索内核的原始输出（未做高亮/格式化），便于评测模块复用。
 */
public record ScoredFaq(
        Long id,
        String code,
        String question,
        String answer,
        String category,
        double score,
        List<String> matchedTerms
) {
}
