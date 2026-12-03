package com.nlp.faq.domain;

import java.util.Arrays;

/**
 * 三路对照策略。前两路都是 BM25，区别只在切分方式；
 * 第三路是没有索引、没有词权重的字符串包含匹配，作为最朴素的基线。
 */
public enum SearchStrategy {

    HANLP("hanlp", "HanLP 分词 + BM25", "词粒度：按词建倒排，词权重由 BM25 计算"),
    BIGRAM("bigram", "字二元切分 + BM25", "字粒度：相邻两字为一个词项，无需词典"),
    HYBRID("hybrid", "词 + 字混合召回", "RRF 融合：两路召回结果按倒数排名加权合并"),
    SUBSTRING("substring", "直接包含匹配（无索引）", "字符串基线：查询词出现在文本中即命中，按出现次数打分");

    private final String code;
    private final String label;
    private final String description;

    SearchStrategy(String code, String label, String description) {
        this.code = code;
        this.label = label;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }

    public static SearchStrategy fromCode(String code) {
        if (code == null || code.isBlank()) {
            return HANLP;
        }
        return Arrays.stream(values())
                .filter(s -> s.code.equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElse(HANLP);
    }
}
