package com.nlp.faq.service;

import com.nlp.faq.config.DataInitializer;
import com.nlp.faq.domain.Faq;
import com.nlp.faq.dto.FaqForm;
import com.nlp.faq.dto.StatsResponse;
import com.nlp.faq.repo.FaqRepository;
import com.nlp.faq.repo.SearchLogRepository;
import com.nlp.faq.search.FaqIndexManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库管理。任何写操作后立即重建内存索引——数据量小，
 * 一致性比性能重要，也避免出现"改了数据搜不到"的经典问题。
 */
@Service
public class FaqService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final FaqRepository faqRepository;
    private final SearchLogRepository searchLogRepository;
    private final FaqIndexManager indexManager;
    private final DataInitializer dataInitializer;

    public FaqService(FaqRepository faqRepository,
                      SearchLogRepository searchLogRepository,
                      FaqIndexManager indexManager,
                      DataInitializer dataInitializer) {
        this.faqRepository = faqRepository;
        this.searchLogRepository = searchLogRepository;
        this.indexManager = indexManager;
        this.dataInitializer = dataInitializer;
    }

    public List<Faq> list(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return faqRepository.findAll().stream()
                    .sorted(Comparator.comparing(Faq::getId))
                    .toList();
        }
        String kw = keyword.trim();
        return faqRepository.findByQuestionContainingIgnoreCaseOrAnswerContainingIgnoreCase(kw, kw);
    }

    @Transactional
    public Faq create(FaqForm form) {
        Faq faq = new Faq();
        faq.setCode(resolveCode(form.code(), null));
        faq.setQuestion(form.question().trim());
        faq.setAnswer(form.answer().trim());
        faq.setCategory(form.category() == null || form.category().isBlank() ? "未分类" : form.category().trim());
        faq.setEnabled(form.enabled() == null || form.enabled());
        Faq saved = faqRepository.save(faq);
        rebuild();
        return saved;
    }

    @Transactional
    public Faq update(Long id, FaqForm form) {
        Faq faq = faqRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("FAQ 不存在：" + id));
        faq.setCode(resolveCode(form.code(), id));
        faq.setQuestion(form.question().trim());
        faq.setAnswer(form.answer().trim());
        faq.setCategory(form.category() == null || form.category().isBlank() ? "未分类" : form.category().trim());
        if (form.enabled() != null) {
            faq.setEnabled(form.enabled());
        }
        Faq saved = faqRepository.save(faq);
        rebuild();
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        faqRepository.deleteById(id);
        rebuild();
    }

    /** 恢复内置语料：清空后用 classpath 里的 JSON 重新导入。 */
    @Transactional
    public int reseed() {
        faqRepository.deleteAll();
        List<Faq> faqs = dataInitializer.loadCorpus();
        faqRepository.saveAll(faqs);
        rebuild();
        return faqs.size();
    }

    public void rebuild() {
        indexManager.rebuild(faqRepository.findByEnabledTrueOrderByIdAsc());
    }

    public StatsResponse stats() {
        List<Faq> all = faqRepository.findAll();
        Map<String, Long> byCategory = new LinkedHashMap<>();
        all.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        f -> f.getCategory() == null ? "未分类" : f.getCategory(),
                        java.util.stream.Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(e -> byCategory.put(e.getKey(), e.getValue()));

        List<String> topQueries = new ArrayList<>();
        for (Object[] row : searchLogRepository.findTopQueries(PageRequest.of(0, 5))) {
            topQueries.add(row[0] + " ×" + row[1]);
        }

        return new StatsResponse(
                all.size(),
                all.stream().filter(Faq::isEnabled).count(),
                byCategory,
                indexManager.isReady(),
                indexManager.getLastBuildAt() == null ? "尚未构建" : indexManager.getLastBuildAt().format(TIME_FMT),
                searchLogRepository.count(),
                topQueries
        );
    }

    private String resolveCode(String code, Long selfId) {
        if (code == null || code.isBlank()) {
            return "U" + System.currentTimeMillis() % 1000000;
        }
        String trimmed = code.trim();
        faqRepository.findByCode(trimmed).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                throw new IllegalArgumentException("编号已存在：" + trimmed);
            }
        });
        return trimmed;
    }
}
