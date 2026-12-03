package com.nlp.faq.web;

import com.nlp.faq.domain.Faq;
import com.nlp.faq.domain.SearchLog;
import com.nlp.faq.dto.FaqForm;
import com.nlp.faq.dto.StatsResponse;
import com.nlp.faq.nlp.SynonymExpander;
import com.nlp.faq.repo.SearchLogRepository;
import com.nlp.faq.service.FaqService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 知识库管理接口（后台用）。
 */
@RestController
@RequestMapping("/api")
public class FaqApiController {

    private final FaqService faqService;
    private final SearchLogRepository searchLogRepository;
    private final SynonymExpander synonymExpander;

    public FaqApiController(FaqService faqService,
                            SearchLogRepository searchLogRepository,
                            SynonymExpander synonymExpander) {
        this.faqService = faqService;
        this.searchLogRepository = searchLogRepository;
        this.synonymExpander = synonymExpander;
    }

    @GetMapping("/faqs")
    public List<Faq> list(@RequestParam(value = "keyword", required = false) String keyword) {
        return faqService.list(keyword);
    }

    @PostMapping("/faqs")
    public Faq create(@Valid @RequestBody FaqForm form) {
        return faqService.create(form);
    }

    @PutMapping("/faqs/{id}")
    public Faq update(@PathVariable Long id, @Valid @RequestBody FaqForm form) {
        return faqService.update(id, form);
    }

    @DeleteMapping("/faqs/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        faqService.delete(id);
        return Map.of("deleted", id);
    }

    @PostMapping("/index/rebuild")
    public Map<String, Object> rebuild() {
        faqService.rebuild();
        return Map.of("ok", true, "documents", faqService.stats().total());
    }

    @PostMapping("/admin/reseed")
    public Map<String, Object> reseed() {
        int count = faqService.reseed();
        return Map.of("ok", true, "imported", count);
    }

    @GetMapping("/stats")
    public StatsResponse stats() {
        return faqService.stats();
    }

    @GetMapping("/logs")
    public List<SearchLog> logs() {
        return searchLogRepository.findTop20ByOrderByIdDesc();
    }

    @GetMapping("/synonyms")
    public Map<String, List<String>> synonyms() {
        return synonymExpander.dictionary();
    }
}
