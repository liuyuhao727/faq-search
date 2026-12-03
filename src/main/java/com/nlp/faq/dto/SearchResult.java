package com.nlp.faq.dto;

import java.util.List;

/**
 * 一次检索的完整结果，包含中间过程（分词结果、同义词扩展、耗时），
 * 这些字段在前端是"可解释性"的展示点，也是答辩时讲清流程的证据。
 */
public record SearchResult(
        String query,
        String strategy,
        String strategyLabel,
        String strategyDescription,
        List<String> tokens,
        List<String> expandedTerms,
        int totalHits,
        long costMs,
        List<SearchHit> hits
) {
}
