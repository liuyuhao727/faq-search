package com.nlp.faq.web;

import com.nlp.faq.domain.SearchStrategy;
import com.nlp.faq.dto.SearchResult;
import com.nlp.faq.service.SearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 检索接口。前端页面与外部调用共用同一套逻辑。
 */
@RestController
@RequestMapping("/api")
public class SearchApiController {

    private final SearchService searchService;

    public SearchApiController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/search")
    public SearchResult search(@RequestParam("q") String q,
                               @RequestParam(value = "strategy", defaultValue = "hanlp") String strategy,
                               @RequestParam(value = "category", required = false) String category,
                               @RequestParam(value = "topK", defaultValue = "8") int topK) {
        SearchStrategy parsed = SearchStrategy.fromCode(strategy);
        return searchService.search(q, parsed, topK, category, true);
    }

    @GetMapping("/suggest")
    public List<String> suggest(@RequestParam("q") String q,
                                @RequestParam(value = "limit", defaultValue = "6") int limit) {
        return searchService.suggest(q, limit);
    }
}
