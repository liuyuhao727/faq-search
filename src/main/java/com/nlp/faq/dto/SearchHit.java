package com.nlp.faq.dto;

import java.util.List;

/**
 * 单条检索结果。questionHtml / answerHtml 是已做转义和 &lt;mark&gt; 标注的富文本，
 * 前端直接渲染即可。
 */
public record SearchHit(
        Long id,
        String code,
        String question,
        String answer,
        String category,
        double score,
        List<String> matchedTerms,
        String questionHtml,
        String answerHtml
) {
}
