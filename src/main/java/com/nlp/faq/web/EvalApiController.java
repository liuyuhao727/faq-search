package com.nlp.faq.web;

import com.nlp.faq.dto.EvalCase;
import com.nlp.faq.dto.EvalReport;
import com.nlp.faq.service.EvalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 评测接口：一个请求跑完三种策略，直接返回可渲染的指标结构。
 */
@RestController
@RequestMapping("/api/eval")
public class EvalApiController {

    private final EvalService evalService;

    public EvalApiController(EvalService evalService) {
        this.evalService = evalService;
    }

    @GetMapping("/run")
    public EvalReport run(@RequestParam(value = "topK", defaultValue = "3") int topK) {
        return evalService.run(topK);
    }

    @GetMapping("/cases")
    public List<EvalCase> cases() {
        return evalService.cases();
    }
}
