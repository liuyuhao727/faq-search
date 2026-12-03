package com.nlp.faq.service;

import com.nlp.faq.config.FaqProperties;
import com.nlp.faq.domain.SearchLog;
import com.nlp.faq.domain.SearchStrategy;
import com.nlp.faq.dto.SearchHit;
import com.nlp.faq.dto.SearchResult;
import com.nlp.faq.nlp.AnalyzerUtils;
import com.nlp.faq.nlp.Highlighter;
import com.nlp.faq.nlp.SynonymExpander;
import com.nlp.faq.repo.SearchLogRepository;
import com.nlp.faq.search.FaqIndexManager;
import com.nlp.faq.search.ScoredFaq;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 检索编排：分词 → 同义词扩展 → 索引打分 → 高亮 → 日志。
 */
@Service
public class SearchService {

    /** RRF 平滑常数，取 60 是文献里的常用默认值 */
    private static final int RRF_K = 60;
    /** 每路召回取前 N 条参与融合 */
    private static final int RRF_DEPTH = 20;
    private static final double WORD_WEIGHT = 1.0;
    private static final double CHAR_WEIGHT = 0.8;

    private final FaqIndexManager indexManager;
    private final SynonymExpander synonymExpander;
    private final FaqProperties properties;
    private final SearchLogRepository searchLogRepository;

    public SearchService(FaqIndexManager indexManager,
                         SynonymExpander synonymExpander,
                         FaqProperties properties,
                         SearchLogRepository searchLogRepository) {
        this.indexManager = indexManager;
        this.synonymExpander = synonymExpander;
        this.properties = properties;
        this.searchLogRepository = searchLogRepository;
    }

    /** 检索并返回可解释的完整结果（带高亮），用于页面与 API。 */
    public SearchResult search(String rawQuery, SearchStrategy strategy, int topK, String category, boolean writeLog) {
        long start = System.nanoTime();
        String query = rawQuery == null ? "" : rawQuery.trim();
        List<String> tokens = tokensOf(query, strategy);
        List<String> expanded = expandable(strategy) ? synonymExpander.expand(tokens) : List.of();
        List<ScoredFaq> scored = searchRaw(query, strategy, topK, category);
        long costMs = Math.max(0, (System.nanoTime() - start) / 1_000_000);

        List<SearchHit> hits = new ArrayList<>(scored.size());
        List<String> highlightTerms = new ArrayList<>(tokens);
        highlightTerms.addAll(expanded);
        for (ScoredFaq item : scored) {
            hits.add(new SearchHit(
                    item.id(), item.code(), item.question(), item.answer(), item.category(),
                    round(item.score()), item.matchedTerms(),
                    Highlighter.highlight(item.question(), highlightTerms),
                    Highlighter.highlight(item.answer(), highlightTerms)
            ));
        }

        if (writeLog && !query.isEmpty()) {
            searchLogRepository.save(new SearchLog(
                    truncate(query, 300),
                    strategy.getCode(),
                    hits.isEmpty() ? null : hits.get(0).code(),
                    hits.isEmpty() ? 0 : hits.get(0).score(),
                    hits.size(),
                    costMs
            ));
        }

        return new SearchResult(query, strategy.getCode(), strategy.getLabel(), strategy.getDescription(),
                tokens, expanded, hits.size(), costMs, hits);
    }

    /** 纯检索，不写日志、不做高亮，供评测模块复用，保证评测走的是同一条代码路径。 */
    public List<ScoredFaq> searchRaw(String rawQuery, SearchStrategy strategy, int topK, String category) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        int limit = Math.min(Math.max(topK, 1), 50);
        if (query.isEmpty()) {
            return List.of();
        }
        if (strategy == SearchStrategy.HYBRID) {
            return hybridSearch(query, limit, category);
        }
        List<String> tokens = tokensOf(query, strategy);
        if (strategy == SearchStrategy.SUBSTRING) {
            return indexManager.searchSubstring(query, tokens, limit, category);
        }
        List<String> expanded = expandable(strategy) ? synonymExpander.expand(tokens) : List.of();
        return indexManager.searchLexical(strategy, tokens, expanded, limit, category);
    }

    /**
     * 混合召回：词粒度解决"意思对得上"，字粒度解决"没对上词也能撞上"。
     * <p>
     * 两路分数量纲不同（BM25 绝对值不可比），因此不直接相加，而用 RRF
     * （Reciprocal Rank Fusion）只融合排名：score = Σ w / (k + rank)。
     * 这是工业界做多路召回的常规做法，实现只有二十行，效果却比调权重稳。
     */
    private List<ScoredFaq> hybridSearch(String query, int limit, String category) {
        List<String> wordTokens = AnalyzerUtils.tokens(indexManager.analyzerOf(SearchStrategy.HANLP), query);
        List<String> expanded = properties.isSynonymEnabled() ? synonymExpander.expand(wordTokens) : List.of();
        List<ScoredFaq> wordHits = indexManager.searchLexical(
                SearchStrategy.HANLP, wordTokens, expanded, RRF_DEPTH, category);
        List<String> charTokens = AnalyzerUtils.tokens(indexManager.analyzerOf(SearchStrategy.BIGRAM), query);
        List<ScoredFaq> charHits = indexManager.searchLexical(
                SearchStrategy.BIGRAM, charTokens, List.of(), RRF_DEPTH, category);
        return fuse(wordHits, charHits, limit);
    }

    private List<ScoredFaq> fuse(List<ScoredFaq> wordHits, List<ScoredFaq> charHits, int limit) {
        Map<String, Double> scores = new LinkedHashMap<>();
        Map<String, ScoredFaq> docs = new LinkedHashMap<>();
        Map<String, Set<String>> terms = new LinkedHashMap<>();

        accumulate(wordHits, WORD_WEIGHT, scores, docs, terms);
        accumulate(charHits, CHAR_WEIGHT, scores, docs, terms);

        return docs.values().stream()
                .map(doc -> new ScoredFaq(doc.id(), doc.code(), doc.question(), doc.answer(), doc.category(),
                        scores.get(doc.code()), new ArrayList<>(terms.getOrDefault(doc.code(), Set.of()))))
                .sorted(Comparator.comparingDouble(ScoredFaq::score).reversed())
                .limit(limit)
                .toList();
    }

    private void accumulate(List<ScoredFaq> hits, double weight,
                            Map<String, Double> scores,
                            Map<String, ScoredFaq> docs,
                            Map<String, Set<String>> terms) {
        for (int i = 0; i < hits.size(); i++) {
            ScoredFaq hit = hits.get(i);
            scores.merge(hit.code(), weight / (RRF_K + i + 1.0), Double::sum);
            docs.putIfAbsent(hit.code(), hit);
            Set<String> bucket = terms.computeIfAbsent(hit.code(), key -> new LinkedHashSet<>());
            if (hit.matchedTerms() != null) {
                bucket.addAll(hit.matchedTerms());
            }
        }
    }

    /**
     * 展示用的分词结果：字符串基线本身不切词，但界面上仍展示 HanLP 的切分，
     * 便于对比"如果切了词会怎样"。
     */
    public List<String> tokensOf(String query, SearchStrategy strategy) {
        SearchStrategy analyzerStrategy =
                (strategy == SearchStrategy.SUBSTRING || strategy == SearchStrategy.HYBRID)
                        ? SearchStrategy.HANLP : strategy;
        return AnalyzerUtils.tokens(indexManager.analyzerOf(analyzerStrategy), query);
    }

    /** 输入联想：直接在标题上做子串匹配，够用且零成本。 */
    public List<String> suggest(String prefix, int limit) {
        String p = prefix == null ? "" : prefix.trim().toLowerCase();
        if (p.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (var faq : indexManager.snapshot()) {
            if (faq.getQuestion().toLowerCase().contains(p)) {
                out.add(faq.getQuestion());
                if (out.size() >= limit) {
                    break;
                }
            }
        }
        return out;
    }

    private boolean expandable(SearchStrategy strategy) {
        return properties.isSynonymEnabled()
                && (strategy == SearchStrategy.HANLP || strategy == SearchStrategy.HYBRID);
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
