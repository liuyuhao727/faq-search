package com.nlp.faq.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nlp.faq.domain.Faq;
import com.nlp.faq.repo.FaqRepository;
import com.nlp.faq.search.FaqIndexManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 启动时导入内置语料并建立索引。
 * 数据库为空才导入，避免每次重启把人工修改覆盖掉。
 */
@Component
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private static final String CORPUS = "data/faq-corpus.json";

    private final FaqRepository faqRepository;
    private final FaqIndexManager indexManager;
    private final FaqProperties properties;
    private final ObjectMapper objectMapper;

    public DataInitializer(FaqRepository faqRepository,
                           FaqIndexManager indexManager,
                           FaqProperties properties,
                           ObjectMapper objectMapper) {
        this.faqRepository = faqRepository;
        this.indexManager = indexManager;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (properties.isInitData() && faqRepository.count() == 0) {
            List<Faq> faqs = loadCorpus();
            faqRepository.saveAll(faqs);
            log.info("已导入内置 FAQ 语料 {} 条", faqs.size());
        }
        indexManager.rebuild(faqRepository.findByEnabledTrueOrderByIdAsc());
    }

    public List<Faq> loadCorpus() {
        try (InputStream in = new ClassPathResource(CORPUS).getInputStream()) {
            List<FaqSeed> seeds = objectMapper.readValue(in, new TypeReference<List<FaqSeed>>() {
            });
            List<Faq> faqs = new ArrayList<>(seeds.size());
            for (FaqSeed seed : seeds) {
                faqs.add(new Faq(seed.code(), seed.question(), seed.answer(), seed.category()));
            }
            return faqs;
        } catch (IOException e) {
            throw new IllegalStateException("内置语料读取失败：" + CORPUS, e);
        }
    }
}
