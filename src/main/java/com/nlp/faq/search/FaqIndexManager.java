package com.nlp.faq.search;

import com.nlp.faq.config.FaqProperties;
import com.nlp.faq.domain.Faq;
import com.nlp.faq.domain.SearchStrategy;
import com.nlp.faq.nlp.HanLpAnalyzer;
import com.nlp.faq.nlp.HanLpSegmenter;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.cjk.CJKAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.BoostQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.PhraseQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 索引管理器：为两路词项检索各建一套内存索引（HanLP 词切分 / CJK 字二元），
 * 另保留一份数据快照供字符串基线使用。
 * <p>
 * 索引放在 ByteBuffersDirectory（纯内存），启动时全量重建。数据集只有几百条，
 * 重建耗时在毫秒级，换来的是零文件锁、零外部服务、迁移即跑。
 */
@Service
public class FaqIndexManager {

    private static final Logger log = LoggerFactory.getLogger(FaqIndexManager.class);

    private static final String F_CODE = "code";
    private static final String F_ID = "id";
    private static final String F_QUESTION = "question";
    private static final String F_ANSWER = "answer";
    private static final String F_CATEGORY = "category";

    private final HanLpSegmenter segmenter;
    private final FaqProperties properties;
    private final HanLpAnalyzer hanLpAnalyzer;
    private final Analyzer bigramAnalyzer = new CJKAnalyzer();

    private final Map<SearchStrategy, IndexHolder> holders = new EnumMap<>(SearchStrategy.class);

    private volatile List<Faq> snapshot = List.of();
    private volatile LocalDateTime lastBuildAt;
    private volatile boolean ready;

    public FaqIndexManager(HanLpSegmenter segmenter, FaqProperties properties) {
        this.segmenter = segmenter;
        this.properties = properties;
        this.hanLpAnalyzer = new HanLpAnalyzer(segmenter);
    }

    /** 与策略配套的分析器：查询侧必须和索引侧一致，否则词项对不上。 */
    public Analyzer analyzerOf(SearchStrategy strategy) {
        return strategy == SearchStrategy.BIGRAM ? bigramAnalyzer : hanLpAnalyzer;
    }

    public synchronized void rebuild(List<Faq> faqs) {
        long start = System.currentTimeMillis();
        this.snapshot = List.copyOf(faqs);
        buildLexicalIndex(SearchStrategy.HANLP, faqs);
        buildLexicalIndex(SearchStrategy.BIGRAM, faqs);
        this.lastBuildAt = LocalDateTime.now();
        this.ready = true;
        log.info("索引重建完成：{} 条 FAQ，两套索引，耗时 {} ms", faqs.size(), System.currentTimeMillis() - start);
    }

    private void buildLexicalIndex(SearchStrategy strategy, List<Faq> faqs) {
        Directory directory = null;
        DirectoryReader reader = null;
        try {
            directory = new ByteBuffersDirectory();
            IndexWriterConfig config = new IndexWriterConfig(analyzerOf(strategy));
            config.setSimilarity(similarity());
            config.setOpenMode(IndexWriterConfig.OpenMode.CREATE);
            try (IndexWriter writer = new IndexWriter(directory, config)) {
                for (Faq faq : faqs) {
                    Document doc = new Document();
                    doc.add(new StringField(F_CODE, faq.getCode(), Field.Store.YES));
                    doc.add(new StoredField(F_ID, faq.getId() == null ? -1L : faq.getId()));
                    doc.add(new TextField(F_QUESTION, faq.getQuestion(), Field.Store.YES));
                    doc.add(new TextField(F_ANSWER, faq.getAnswer(), Field.Store.YES));
                    doc.add(new StringField(F_CATEGORY, nullToEmpty(faq.getCategory()), Field.Store.YES));
                    writer.addDocument(doc);
                }
                writer.commit();
            }
            reader = DirectoryReader.open(directory);
            IndexHolder old = holders.put(strategy, new IndexHolder(directory, reader));
            closeQuietly(old);
        } catch (IOException e) {
            closeQuietly(reader);
            closeQuietly(directory);
            throw new UncheckedIOException("构建索引失败：" + strategy, e);
        }
    }

    private BM25Similarity similarity() {
        return new BM25Similarity(properties.getBm25().getK1(), properties.getBm25().getB());
    }

    /**
     * 词项检索（HanLP / 字二元共用），题目字段加权 2.0，答案字段 1.0。
     */
    public List<ScoredFaq> searchLexical(SearchStrategy strategy, List<String> terms,
                                         List<String> expandedTerms, int topK, String category) {
        IndexHolder holder = holders.get(strategy);
        if (holder == null || terms.isEmpty()) {
            return List.of();
        }
        BooleanQuery.Builder builder = new BooleanQuery.Builder();
        for (String term : terms) {
            builder.add(new BoostQuery(new TermQuery(new Term(F_QUESTION, term)), 2.0f), BooleanClause.Occur.SHOULD);
            builder.add(new BoostQuery(new TermQuery(new Term(F_ANSWER, term)), 1.0f), BooleanClause.Occur.SHOULD);
        }
        for (String term : expandedTerms) {
            builder.add(new BoostQuery(new TermQuery(new Term(F_QUESTION, term)), 1.0f), BooleanClause.Occur.SHOULD);
            builder.add(new BoostQuery(new TermQuery(new Term(F_ANSWER, term)), 0.5f), BooleanClause.Occur.SHOULD);
        }
        // 邻近度加权：查询词在题目中相邻出现，说明语义更贴近，额外加分。
        // 这是纯词袋 BM25 缺的能力——它只知道"词出现过"，不知道"词挨在一起"。
        for (int i = 0; i + 1 < terms.size(); i++) {
            String left = terms.get(i);
            String right = terms.get(i + 1);
            if (left.equals(right)) {
                continue;
            }
            PhraseQuery phrase = new PhraseQuery.Builder()
                    .add(new Term(F_QUESTION, left), i)
                    .add(new Term(F_QUESTION, right), i + 1)
                    .setSlop(1)
                    .build();
            builder.add(new BoostQuery(phrase, 2.5f), BooleanClause.Occur.SHOULD);
        }
        if (category != null && !category.isBlank()) {
            builder.add(new TermQuery(new Term(F_CATEGORY, category)), BooleanClause.Occur.FILTER);
        }
        Query query = builder.build();

        try {
            IndexSearcher searcher = new IndexSearcher(holder.reader());
            searcher.setSimilarity(similarity());
            TopDocs topDocs = searcher.search(query, Math.max(topK, 1));
            List<ScoredFaq> results = new ArrayList<>(topDocs.scoreDocs.length);
            Set<String> highlightTerms = new LinkedHashSet<>(terms);
            highlightTerms.addAll(expandedTerms);
            for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                Document doc = searcher.storedFields().document(scoreDoc.doc);
                String question = doc.get(F_QUESTION);
                String answer = doc.get(F_ANSWER);
                results.add(new ScoredFaq(
                        doc.getField(F_ID) == null ? null : doc.getField(F_ID).numericValue().longValue(),
                        doc.get(F_CODE),
                        question,
                        shortAnswer(answer),
                        doc.get(F_CATEGORY),
                        scoreDoc.score,
                        matchedTerms(highlightTerms, question, answer)
                ));
            }
            return results;
        } catch (IOException e) {
            throw new UncheckedIOException("检索失败：" + strategy, e);
        }
    }

    /**
     * 最朴素的基线：不做倒排索引，直接在原始字符串上数查询串出现次数。
     * <p>
     * 打分 = 3 × 题目中完整查询串出现次数 + 1 × 答案中出现次数 + 0.5 × 命中的查询词的个数。
     * 之所以加上第三项，是为了让它在"查询词没有连续出现"时也能给出结果，
     * 否则它在评测里会输得太无说服力，失去对照意义。
     */
    public List<ScoredFaq> searchSubstring(String rawQuery, List<String> terms, int topK, String category) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            return List.of();
        }
        List<ScoredFaq> scored = new ArrayList<>();
        for (Faq faq : snapshot) {
            if (category != null && !category.isBlank() && !category.equals(faq.getCategory())) {
                continue;
            }
            int inQuestion = countOccurrences(faq.getQuestion(), query);
            int inAnswer = countOccurrences(faq.getAnswer(), query);
            double score = 3.0 * inQuestion + 1.0 * inAnswer;
            List<String> matched = new ArrayList<>();
            for (String term : terms) {
                if (faq.getQuestion().contains(term) || faq.getAnswer().contains(term)) {
                    matched.add(term);
                    score += 0.5;
                }
            }
            if (score <= 0) {
                continue;
            }
            scored.add(new ScoredFaq(faq.getId(), faq.getCode(), faq.getQuestion(),
                    shortAnswer(faq.getAnswer()), faq.getCategory(), score, matched));
        }
        scored.sort(Comparator.comparingDouble(ScoredFaq::score).reversed());
        return scored.size() > topK ? new ArrayList<>(scored.subList(0, topK)) : scored;
    }

    private List<String> matchedTerms(Set<String> candidates, String question, String answer) {
        List<String> matched = new ArrayList<>();
        for (String term : candidates) {
            if ((question != null && question.contains(term)) || (answer != null && answer.contains(term))) {
                matched.add(term);
            }
        }
        return matched;
    }

    private static int countOccurrences(String text, String needle) {
        if (text == null || needle == null || needle.isEmpty()) {
            return 0;
        }
        int count = 0;
        int from = 0;
        while (true) {
            int idx = text.indexOf(needle, from);
            if (idx < 0) {
                break;
            }
            count++;
            from = idx + needle.length();
        }
        return count;
    }

    private static String shortAnswer(String answer) {
        return answer == null ? "" : answer;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public List<Faq> snapshot() {
        return snapshot;
    }

    public boolean isReady() {
        return ready;
    }

    public LocalDateTime getLastBuildAt() {
        return lastBuildAt;
    }

    public int documentCount() {
        return snapshot.size();
    }

    public HanLpSegmenter segmenter() {
        return segmenter;
    }

    private static void closeQuietly(IndexHolder holder) {
        if (holder == null) {
            return;
        }
        try {
            holder.reader().close();
        } catch (IOException ignored) {
            // ignore
        }
        try {
            holder.directory().close();
        } catch (IOException ignored) {
            // ignore
        }
    }

    private static void closeQuietly(DirectoryReader reader) {
        if (reader != null) {
            try {
                reader.close();
            } catch (IOException ignored) {
                // ignore
            }
        }
    }

    private static void closeQuietly(Directory directory) {
        if (directory != null) {
            try {
                directory.close();
            } catch (IOException ignored) {
                // ignore
            }
        }
    }

    private record IndexHolder(Directory directory, DirectoryReader reader) {
    }
}
