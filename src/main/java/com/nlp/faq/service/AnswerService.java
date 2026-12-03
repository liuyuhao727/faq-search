package com.nlp.faq.service;

import com.nlp.faq.domain.Faq;
import com.nlp.faq.domain.SearchStrategy;
import com.nlp.faq.dto.AnswerResponse;
import com.nlp.faq.nlp.SynonymExpander;
import com.nlp.faq.search.FaqIndexManager;
import com.nlp.faq.search.ScoredFaq;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 答案生成（文本生成功能）。
 * <p>
 * 采用**抽取式生成**：先混合检索取候选，再把答案切句、按相关度打分、去重，
 * 重新组织成一段带出处标注的回答。全程本地计算，不调用任何大模型 API。
 * <p>
 * 一个关键设计：给查询词算 IDF。因为"校园卡""宿舍"这类类别词在语料里到处都有，
 * 只按"命中没命中"打分，会让每条 FAQ 的无关句子都拿到高分——生成出来的回答就会
 * 一本正经地胡说。用 IDF 加权后，真正有区分度的词（"一卡通""外星人"）才说了算。
 */
@Service
public class AnswerService {

    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_BULLETS = 4;
    private static final int MIN_SENTENCE_LEN = 6;
    private static final int BULLET_MAX_LEN = 130;
    private static final int MAX_QUERY_LEN = 200;
    private static final double DEDUPE_THRESHOLD = 0.7;

    /** 打分权重：查询概念覆盖 0.6、字面重合 0.2、句内位置 0.2 */
    private static final double W_COVERAGE = 0.60;
    private static final double W_CHAR = 0.20;
    private static final double W_POSITION = 0.20;
    /** 句子入选的最低基础分，低于它就认为"和问题无关" */
    private static final double MIN_SENTENCE_SCORE = 0.34;
    /** 相对门槛：概念覆盖不到最贴题那句的这个比例，就不算要点 */
    private static final double RELATIVE_COVERAGE = 0.6;
    /** 首位概念比次位概念重要这么多倍、且完全没命中时，判为"答非所问" */
    private static final double DOMINANT_RATIO = 1.4;

    private static final Pattern SENTENCE_SPLIT = Pattern.compile("(?<=[。！？!?；;\\n])");

    private final SearchService searchService;
    private final SynonymExpander synonymExpander;
    private final FaqIndexManager indexManager;

    public AnswerService(SearchService searchService, SynonymExpander synonymExpander,
                         FaqIndexManager indexManager) {
        this.searchService = searchService;
        this.synonymExpander = synonymExpander;
        this.indexManager = indexManager;
    }

    public AnswerResponse answer(String rawQuery, Integer topK, String category) {
        long start = System.nanoTime();
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            throw new IllegalArgumentException("请先输入一个问题");
        }
        StringBuilder note = new StringBuilder();
        if (query.length() > MAX_QUERY_LEN) {
            query = query.substring(0, MAX_QUERY_LEN);
            note.append("输入过长，已截断为前 ").append(MAX_QUERY_LEN).append(" 字符。");
        }

        int limit = Math.min(Math.max(topK == null ? DEFAULT_TOP_K : topK, 1), 10);
        List<String> tokens = searchService.tokensOf(query, SearchStrategy.HYBRID);
        List<Concept> concepts = buildConcepts(tokens);
        List<String> expanded = synonymExpander.expand(tokens);

        List<ScoredFaq> hits = searchService.searchRaw(query, SearchStrategy.HYBRID, limit, category);
        if (hits.isEmpty()) {
            return fallback(query, tokens, expanded, note.toString(), start);
        }

        boolean answered = dominantConceptMissing(concepts, hits.get(0));
        List<Candidate> candidates = collectCandidates(query, hits, concepts);
        List<Candidate> bullets = pickBullets(candidates);

        // 相关度不足：要么没有一句达标，要么查询里最有区分度的词在语料里压根不存在
        if (bullets.isEmpty() || answered) {
            String weakReason = answered
                    ? "问题里的核心词「" + dominantTerm(concepts) + "」在知识库中没有出现，系统无法据此作答。"
                    : "候选条目的句子与问题的相关度都低于阈值，不足以支撑一段回答。";
            return weak(query, hits, tokens, expanded, concepts, note + weakReason, start);
        }

        Map<String, Integer> usage = new LinkedHashMap<>();
        for (Candidate c : bullets) {
            usage.merge(c.source().code(), 1, Integer::sum);
        }
        List<AnswerResponse.Bullet> bulletDtos = new ArrayList<>();
        for (Candidate c : bullets) {
            bulletDtos.add(new AnswerResponse.Bullet(
                    c.text(), c.source().code(), c.source().question(), round(c.score())));
        }
        List<AnswerResponse.Source> sources = new ArrayList<>();
        for (ScoredFaq hit : hits) {
            Integer used = usage.get(hit.code());
            if (used != null) {
                sources.add(new AnswerResponse.Source(
                        hit.code(), hit.question(), hit.category(), round(hit.score()), used));
            }
        }

        boolean singleSource = sources.size() == 1;
        String mode = singleSource ? "single" : "fusion";
        String modeLabel = singleSource ? "单条精确引用" : "多来源摘要";

        double confidence = conceptCoverage(concepts, hits.get(0).question() + hits.get(0).answer());
        String confidenceLabel = confidence >= 0.75 ? "高" : (confidence >= 0.45 ? "中" : "低");
        String answer = compose(query, bulletDtos, sources.size());
        long costMs = Math.max(0, (System.nanoTime() - start) / 1_000_000);

        note.append("抽取式生成：混合检索取前 ").append(hits.size())
                .append(" 条候选，按 IDF 加权的「概念覆盖 60% + 字面重合 20% + 句内位置 20%」给每个句子打分，")
                .append("去重后取前 ").append(bulletDtos.size()).append(" 句重新组织。")
                .append("全程本地计算，未调用大模型，措辞保持原文不改写。");

        return new AnswerResponse(query, mode, modeLabel, answer, round(confidence), confidenceLabel,
                bulletDtos, sources, tokens, expanded, hits.size(), costMs, note.toString());
    }

    // ---------- 概念与 IDF ----------

    /**
     * 把每个查询词和它的同义词合成一个"概念"，用概念在语料中的最大文档频率算 IDF。
     * 这样"饭卡"（语料里没写过）能借"校园卡"（写了 8 次）拿到合理的权重，
     * 而"外星人"这种语料里根本没有的词会拿到很高的 IDF。
     */
    private List<Concept> buildConcepts(List<String> tokens) {
        List<Faq> corpus = indexManager.snapshot();
        int total = Math.max(corpus.size(), 1);
        List<Concept> concepts = new ArrayList<>();
        for (String token : tokens) {
            // 双向取同义组：既有"一卡通 → 校园卡"，也能反查"丢 → 丢失/遗失"
            Set<String> members = synonymExpander.groupOf(token);
            int bestDf = 0;
            for (String member : members) {
                int df = 0;
                for (Faq faq : corpus) {
                    if ((faq.getQuestion() + faq.getAnswer()).contains(member)) {
                        df++;
                    }
                }
                bestDf = Math.max(bestDf, df);
            }
            // BM25 形式的 IDF：文档频率越高，区分度越低
            double idf = Math.log(1 + (total - bestDf + 0.5) / (bestDf + 0.5));
            concepts.add(new Concept(token, new ArrayList<>(members), bestDf, idf));
        }
        return concepts;
    }

    /** 加权概念覆盖率：命中概念的 IDF 之和 / 全部概念的 IDF 之和 */
    private static double conceptCoverage(List<Concept> concepts, String text) {
        double total = 0;
        double hit = 0;
        for (Concept c : concepts) {
            total += c.idf();
            if (c.matches(text)) {
                hit += c.idf();
            }
        }
        return total <= 0 ? 0 : hit / total;
    }

    /** 最有区分度的概念完全落空，且它明显比第二重要的词更关键 —— 说明是语料外问题 */
    private static boolean dominantConceptMissing(List<Concept> concepts, ScoredFaq top) {
        if (concepts.size() < 1) {
            return false;
        }
        List<Concept> sorted = new ArrayList<>(concepts);
        sorted.sort(Comparator.comparingDouble(Concept::idf).reversed());
        Concept first = sorted.get(0);
        if (first.matches(top.question() + top.answer())) {
            return false;
        }
        // 候选条目本身对问题概念覆盖得还可以，说明只是词形差异，不该判为答非所问
        if (conceptCoverage(concepts, top.question() + top.answer()) >= 0.5) {
            return false;
        }
        if (sorted.size() == 1) {
            return first.df() == 0;
        }
        double second = sorted.get(1).idf();
        return first.idf() >= second * DOMINANT_RATIO && first.df() == 0;
    }

    private static String dominantTerm(List<Concept> concepts) {
        return concepts.stream()
                .max(Comparator.comparingDouble(Concept::idf))
                .map(Concept::name)
                .orElse("");
    }

    // ---------- 选句 ----------

    private List<Candidate> collectCandidates(String query, List<ScoredFaq> hits, List<Concept> concepts) {
        List<Candidate> out = new ArrayList<>();
        for (int rank = 0; rank < hits.size(); rank++) {
            ScoredFaq hit = hits.get(rank);
            double rankWeight = 1.0 / (1.0 + rank * 0.35);
            List<String> sentences = splitSentences(hit.answer());
            for (int pos = 0; pos < sentences.size(); pos++) {
                String sentence = sentences.get(pos).trim();
                if (sentence.length() < MIN_SENTENCE_LEN) {
                    continue;
                }
                double cov = conceptCoverage(concepts, sentence);
                double chr = charCoverage(sentence, query);
                double base = W_COVERAGE * cov + W_CHAR * chr + W_POSITION * positionWeight(pos);
                if (base < MIN_SENTENCE_SCORE) {
                    continue;
                }
                double lengthPenalty = sentence.length() > 110 ? 0.9 : 1.0;
                out.add(new Candidate(clip(sentence), hit, base * rankWeight * lengthPenalty, cov));
            }
        }
        out.sort(Comparator.comparingDouble(Candidate::score).reversed());
        return out;
    }

    private List<Candidate> pickBullets(List<Candidate> candidates) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        // 相对门槛：比最贴题的那句低太多的，就不配当"要点"了。
        // 只看绝对分数不够——"校园卡"这种类别词会让每句都拿到中等分。
        double bestCoverage = candidates.stream().mapToDouble(Candidate::coverage).max().orElse(0);
        List<Candidate> selected = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (selected.size() >= MAX_BULLETS) {
                break;
            }
            if (candidate.coverage() < bestCoverage * RELATIVE_COVERAGE) {
                continue;
            }
            boolean duplicated = selected.stream()
                    .anyMatch(chosen -> similarity(chosen.text(), candidate.text()) > DEDUPE_THRESHOLD);
            if (!duplicated) {
                selected.add(candidate);
            }
        }
        return selected;
    }

    private String compose(String query, List<AnswerResponse.Bullet> bullets, int sourceCount) {
        StringBuilder sb = new StringBuilder();
        sb.append("关于「").append(query).append("」，知识库中的相关说明可以归纳为 ")
                .append(bullets.size()).append(" 点：\n");
        for (int i = 0; i < bullets.size(); i++) {
            AnswerResponse.Bullet b = bullets.get(i);
            sb.append("（").append(i + 1).append("）").append(b.text())
                    .append("〔来源 ").append(b.sourceCode()).append("〕\n");
        }
        sb.append("以上要点自动摘取自 ").append(sourceCount)
                .append(" 条 FAQ，原文未经改写；括号内为来源编号，可在来源列表中核对完整答案。");
        return sb.toString();
    }

    /** 完全没检索到 */
    private AnswerResponse fallback(String query, List<String> tokens, List<String> expanded,
                                    String extraNote, long start) {
        String answer = "知识库里没有找到与「" + query + "」相关的条目。\n"
                + "可以试试：少用口语化表达、改用知识库里的正式说法，或者到「知识库」页面补充这条 FAQ。";
        long costMs = Math.max(0, (System.nanoTime() - start) / 1_000_000);
        return new AnswerResponse(query, "fallback", "未命中兜底", answer, 0, "低",
                List.of(), List.of(), tokens, expanded, 0, costMs,
                extraNote + "检索未命中，未生成内容。问答系统在这种情况下应当承认不知道，而不是编造答案。");
    }

    /** 有候选但相关度不足：给出最接近的一条，同时明确标注"仅供参考" */
    private AnswerResponse weak(String query, List<ScoredFaq> hits, List<String> tokens,
                                List<String> expanded, List<Concept> concepts,
                                String note, long start) {
        ScoredFaq top = hits.get(0);
        // 即使整体相关度不足，也尽量挑这条里最贴题的一句，而不是无脑取第一句
        String text = null;
        double bestScore = -1;
        for (String sentence : splitSentences(top.answer())) {
            if (sentence.length() < MIN_SENTENCE_LEN) {
                continue;
            }
            double sc = conceptCoverage(concepts, sentence) + 0.3 * charCoverage(sentence, query);
            if (sc > bestScore) {
                bestScore = sc;
                text = sentence;
            }
        }
        if (text == null) {
            text = top.answer();
        }
        List<AnswerResponse.Bullet> bullets = List.of(
                new AnswerResponse.Bullet(clip(text), top.code(), top.question(), round(top.score())));
        List<AnswerResponse.Source> sources = List.of(
                new AnswerResponse.Source(top.code(), top.question(), top.category(), round(top.score()), 1));
        String answer = "没有找到与「" + query + "」直接对应的说明，最接近的一条是「" + top.question()
                + "」，但相关度很低，仅供参考：\n" + clip(text);
        long costMs = Math.max(0, (System.nanoTime() - start) / 1_000_000);
        return new AnswerResponse(query, "weak", "相关度不足", answer, 0.1, "低",
                bullets, sources, tokens, expanded, hits.size(), costMs,
                note + "系统在此主动降低了输出强度，避免把不相关内容拼成一段看起来很像答案的话。");
    }

    // ---------- 工具 ----------

    private static List<String> splitSentences(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String part : SENTENCE_SPLIT.split(text)) {
            String s = part.trim();
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    private static double charCoverage(String sentence, String query) {
        Set<String> grams = bigrams(query);
        if (grams.isEmpty()) {
            return 0;
        }
        int hit = 0;
        for (String gram : grams) {
            if (sentence.contains(gram)) {
                hit++;
            }
        }
        return hit / (double) grams.size();
    }

    private static Set<String> bigrams(String text) {
        Set<String> grams = new LinkedHashSet<>();
        String s = text.replaceAll("\\s+", "");
        for (int i = 0; i + 1 < s.length(); i++) {
            grams.add(s.substring(i, i + 2));
        }
        return grams;
    }

    private static double positionWeight(int pos) {
        if (pos == 0) {
            return 1.0;
        }
        if (pos == 1) {
            return 0.65;
        }
        return Math.max(0.25, 0.65 - pos * 0.1);
    }

    private static double similarity(String a, String b) {
        Set<String> ga = bigrams(a);
        Set<String> gb = bigrams(b);
        if (ga.isEmpty() || gb.isEmpty()) {
            return 0;
        }
        Set<String> inter = new HashSet<>(ga);
        inter.retainAll(gb);
        Set<String> union = new HashSet<>(ga);
        union.addAll(gb);
        return inter.size() / (double) union.size();
    }

    private static String clip(String text) {
        String s = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return s.length() <= BULLET_MAX_LEN ? s : s.substring(0, BULLET_MAX_LEN) + "…";
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    /** 一个"概念"：查询词 + 它的同义词 */
    private record Concept(String name, List<String> members, int df, double idf) {
        boolean matches(String text) {
            for (String member : members) {
                if (text.contains(member)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record Candidate(String text, ScoredFaq source, double score, double coverage) {
    }
}
