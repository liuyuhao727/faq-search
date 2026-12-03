package com.nlp.faq.dto;

import java.util.List;
import java.util.Map;

/**
 * 系统概览，管理页顶部卡片用。
 */
public record StatsResponse(
        long total,
        long enabled,
        Map<String, Long> categoryCounts,
        boolean indexReady,
        String lastBuildAt,
        long searchLogCount,
        List<String> topQueries
) {
}
