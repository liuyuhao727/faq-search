package com.nlp.faq.dto;

import java.util.List;

/**
 * 答案生成的输出结构。
 * <p>
 * 这个 DTO 特意把"生成了什么"和"凭什么这么生成"分开放：
 * bullets 是生成的正文，sources / tokens / note 是可解释性证据，
 * 前端据此把中间过程全部摊开给用户看。
 */
public record AnswerResponse(
        /** 用户原始问题（超长时已截断） */
        String query,
        /** single / fusion / fallback */
        String mode,
        /** 中文模式名，直接用于界面展示 */
        String modeLabel,
        /** 组织好的完整回答（纯文本，便于复制与接口调用） */
        String answer,
        /** 0~1，基于首位命中对查询词的覆盖度 */
        double confidence,
        /** 高 / 中 / 低 */
        String confidenceLabel,
        /** 逐句抽取出来的要点，可追溯到具体 FAQ */
        List<Bullet> bullets,
        /** 被引用的 FAQ 列表 */
        List<Source> sources,
        /** 查询侧分词结果 */
        List<String> tokens,
        /** 同义词扩展结果 */
        List<String> expandedTerms,
        /** 参与生成的候选 FAQ 条数 */
        int hitCount,
        long costMs,
        /** 生成方式说明，界面直接展示，避免让人误以为是调大模型 */
        String note
) {

    /** 一句要点 + 它的出处 */
    public record Bullet(String text, String sourceCode, String sourceQuestion, double score) {
    }

    /** 被引用的 FAQ */
    public record Source(String code, String question, String category, double score, int usedBullets) {
    }
}
