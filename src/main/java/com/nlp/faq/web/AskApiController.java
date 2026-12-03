package com.nlp.faq.web;

import com.nlp.faq.dto.AnswerResponse;
import com.nlp.faq.service.AnswerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 答案生成接口。与 /api/search 的区别：search 返回的是"候选列表"，
 * ask 返回的是"组织好的一段回答 + 出处"。
 */
@RestController
@RequestMapping("/api")
public class AskApiController {

    private final AnswerService answerService;

    public AskApiController(AnswerService answerService) {
        this.answerService = answerService;
    }

    @GetMapping("/ask")
    public AnswerResponse ask(@RequestParam("q") String q,
                              @RequestParam(value = "topK", defaultValue = "5") int topK,
                              @RequestParam(value = "category", required = false) String category) {
        return answerService.answer(q, topK, category);
    }
}
