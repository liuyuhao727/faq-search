package com.nlp.faq.web;

import com.nlp.faq.config.FaqProperties;
import com.nlp.faq.domain.SearchStrategy;
import com.nlp.faq.dto.StatsResponse;
import com.nlp.faq.service.EvalService;
import com.nlp.faq.service.FaqService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 页面路由：检索主页、答案生成、知识库管理、评测看板、登录。
 */
@Controller
public class PageController {

    private final FaqService faqService;
    private final EvalService evalService;
    private final FaqProperties properties;

    public PageController(FaqService faqService, EvalService evalService, FaqProperties properties) {
        this.faqService = faqService;
        this.evalService = evalService;
        this.properties = properties;
    }

    @GetMapping("/")
    public String index(Model model) {
        StatsResponse stats = faqService.stats();
        model.addAttribute("strategies", SearchStrategy.values());
        model.addAttribute("stats", stats);
        return "index";
    }

    @GetMapping("/admin")
    public String admin(Model model) {
        StatsResponse stats = faqService.stats();
        model.addAttribute("stats", stats);
        model.addAttribute("categories", stats.categoryCounts().keySet());
        return "admin";
    }

    /** 登录页：只做管理端的写操作鉴权，检索/问答/评测无需登录 */
    @GetMapping("/login")
    public String login(@RequestParam(required = false) String redirect, Model model) {
        model.addAttribute("redirect", redirect == null ? "/admin" : redirect);
        model.addAttribute("authEnabled", properties.getAuth().isEnabled());
        model.addAttribute("demoUser", properties.getAuth().getUsername());
        model.addAttribute("demoPassword", properties.getAuth().getPassword());
        return "login";
    }

    @GetMapping("/eval")
    public String eval(Model model) {
        model.addAttribute("strategies", SearchStrategy.values());
        model.addAttribute("caseCount", evalService.cases().size());
        return "eval";
    }

    /** 答案生成页：检索 + 抽取式生成，文本生成功能的操作入口 */
    @GetMapping("/ask")
    public String ask(Model model) {
        StatsResponse stats = faqService.stats();
        model.addAttribute("stats", stats);
        model.addAttribute("categories", stats.categoryCounts().keySet());
        return "ask";
    }
}
