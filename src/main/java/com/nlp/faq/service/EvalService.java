package com.nlp.faq.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nlp.faq.domain.Faq;
import com.nlp.faq.domain.SearchStrategy;
import com.nlp.faq.dto.EvalCase;
import com.nlp.faq.dto.EvalReport;
import com.nlp.faq.search.FaqIndexManager;
import com.nlp.faq.search.ScoredFaq;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 离线评测：同一批标注查询分别跑三种策略，统计 Recall@1、Recall@3、MRR 与平均耗时。
 * <p>
 * 关键点是三条链路必须走同一个 {@link SearchService#searchRaw}，
 * 只有"策略"这一个变量不同，这样对比才有意义。
 */
@Service
public class EvalService {

    private static final Logger log = LoggerFactory.getLogger(EvalService.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MISS_LIMIT = 6;
    private static final List<String> WARMUP_QUERIES = List.of("图书馆开放时间", "校园卡补办", "奖学金申请");

    private final SearchService searchService;
    private final FaqIndexManager indexManager;
    private final ObjectMapper objectMapper;

    private volatile EvalReport lastReport;

    public EvalService(SearchService searchService, FaqIndexManager indexManager, ObjectMapper objectMapper) {
        this.searchService = searchService;
        this.indexManager = indexManager;
        this.objectMapper = objectMapper;
    }

    public List<EvalCase> cases() {
        try (InputStream in = new ClassPathResource("data/eval-cases.json").getInputStream()) {
            return objectMapper.readValue(in, new TypeReference<List<EvalCase>>() {
            });
        } catch (IOException e) {
            throw new IllegalStateException("评测集读取失败", e);
        }
    }

    public EvalReport run(int topK) {
        List<EvalCase> cases = cases();
        int k = Math.max(topK, 3);
        Map<String, Faq> byCode = indexManager.snapshot().stream()
                .collect(Collectors.toMap(Faq::getCode, Function.identity(), (a, b) -> a));

        Map<SearchStrategy, int[]> rankByStrategy = new EnumMap<>(SearchStrategy.class);
        List<EvalReport.StrategyMetric> metrics = new ArrayList<>();

        for (SearchStrategy strategy : SearchStrategy.values()) {
            warmup(strategy);
            int[] ranks = new int[cases.size()];
            int hit1 = 0;
            int hit3 = 0;
            double mrr = 0;
            long totalNs = 0;
            List<EvalReport.MissCase> misses = new ArrayList<>();

            for (int i = 0; i < cases.size(); i++) {
                EvalCase evalCase = cases.get(i);
                long start = System.nanoTime();
                List<ScoredFaq> hits = searchService.searchRaw(evalCase.query(), strategy, k, null);
                totalNs += System.nanoTime() - start;

                int rank = 0;
                for (int j = 0; j < hits.size(); j++) {
                    if (evalCase.expected().equals(hits.get(j).code())) {
                        rank = j + 1;
                        break;
                    }
                }
                ranks[i] = rank;
                if (rank == 1) {
                    hit1++;
                }
                if (rank >= 1 && rank <= 3) {
                    hit3++;
                }
                if (rank > 0) {
                    mrr += 1.0 / rank;
                } else if (misses.size() < MISS_LIMIT) {
                    Faq expectedFaq = byCode.get(evalCase.expected());
                    misses.add(new EvalReport.MissCase(
                            evalCase.query(),
                            evalCase.type(),
                            expectedFaq == null ? "-" : expectedFaq.getQuestion(),
                            hits.isEmpty() ? "无结果" : hits.get(0).question(),
                            hits.isEmpty() ? 0 : round(hits.get(0).score())
                    ));
                }
            }

            rankByStrategy.put(strategy, ranks);
            int n = cases.size();
            metrics.add(new EvalReport.StrategyMetric(
                    strategy.getCode(),
                    strategy.getLabel(),
                    strategy.getDescription(),
                    round((double) hit1 / n),
                    round((double) hit3 / n),
                    round(mrr / n),
                    round(totalNs / 1_000_000.0 / n),
                    hit1,
                    misses
            ));
            log.info("评测完成 [{}] Recall@1={} Recall@3={} MRR={}",
                    strategy.getCode(), round((double) hit1 / n), round((double) hit3 / n), round(mrr / n));
        }

        List<EvalReport.CaseRow> rows = new ArrayList<>(cases.size());
        for (int i = 0; i < cases.size(); i++) {
            EvalCase evalCase = cases.get(i);
            Map<String, Integer> ranks = new HashMap<>();
            for (SearchStrategy strategy : SearchStrategy.values()) {
                ranks.put(strategy.getCode(), rankByStrategy.get(strategy)[i]);
            }
            Faq expectedFaq = byCode.get(evalCase.expected());
            rows.add(new EvalReport.CaseRow(
                    evalCase.query(),
                    evalCase.type(),
                    evalCase.expected(),
                    expectedFaq == null ? "-" : expectedFaq.getQuestion(),
                    ranks
            ));
        }

        EvalReport report = new EvalReport(
                LocalDateTime.now().format(TIME_FMT),
                cases.size(),
                k,
                indexManager.documentCount(),
                metrics,
                rows
        );
        this.lastReport = report;
        return report;
    }

    public EvalReport lastReport() {
        return lastReport;
    }

    /**
     * 预热：HanLP 首次调用要加载词典、Lucene 首次检索要填缓存，
     * 不预热会让第一个策略的平均耗时偏高，对比就不公平了。
     */
    private void warmup(SearchStrategy strategy) {
        for (String query : WARMUP_QUERIES) {
            searchService.searchRaw(query, strategy, 3, null);
        }
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }
}
