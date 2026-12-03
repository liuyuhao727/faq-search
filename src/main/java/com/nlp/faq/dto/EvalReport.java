package com.nlp.faq.dto;

import java.util.List;
import java.util.Map;

/**
 * 评测报告。字段设计对齐论文里那张"多策略对比表"。
 */
public record EvalReport(
        String generatedAt,
        int caseCount,
        int topK,
        long indexSize,
        List<StrategyMetric> metrics,
        List<CaseRow> cases
) {

    /** 单个策略的汇总指标 */
    public record StrategyMetric(
            String strategy,
            String label,
            String description,
            double recallAt1,
            double recallAt3,
            double mrr,
            double avgCostMs,
            int hitAt1,
            List<MissCase> misses
    ) {
    }

    /** 排名第一但答错的例子，用于错误分析 */
    public record MissCase(
            String query,
            String type,
            String expectedQuestion,
            String gotQuestion,
            double gotScore
    ) {
    }

    /** 逐条明细：每种查询在三个策略下分别排第几（0 表示未进前 3） */
    public record CaseRow(
            String query,
            String type,
            String expected,
            String expectedQuestion,
            Map<String, Integer> ranks
    ) {
    }
}
