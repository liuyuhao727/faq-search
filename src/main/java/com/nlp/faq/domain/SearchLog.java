package com.nlp.faq.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * 检索日志：每次查询落一条，用于统计高频问题与无结果问题，
 * 这部分数据在报告里就是"业务价值"的证据。
 */
@Entity
@Table(name = "search_log")
public class SearchLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "query_text", length = 300)
    private String queryText;

    @Column(length = 20)
    private String strategy;

    @Column(name = "top_code", length = 32)
    private String topCode;

    @Column(name = "top_score")
    private double topScore;

    @Column(name = "result_count")
    private int resultCount;

    @Column(name = "cost_ms")
    private long costMs;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    public SearchLog() {
    }

    public SearchLog(String queryText, String strategy, String topCode, double topScore, int resultCount, long costMs) {
        this.queryText = queryText;
        this.strategy = strategy;
        this.topCode = topCode;
        this.topScore = topScore;
        this.resultCount = resultCount;
        this.costMs = costMs;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getQueryText() {
        return queryText;
    }

    public void setQueryText(String queryText) {
        this.queryText = queryText;
    }

    public String getStrategy() {
        return strategy;
    }

    public void setStrategy(String strategy) {
        this.strategy = strategy;
    }

    public String getTopCode() {
        return topCode;
    }

    public void setTopCode(String topCode) {
        this.topCode = topCode;
    }

    public double getTopScore() {
        return topScore;
    }

    public void setTopScore(double topScore) {
        this.topScore = topScore;
    }

    public int getResultCount() {
        return resultCount;
    }

    public void setResultCount(int resultCount) {
        this.resultCount = resultCount;
    }

    public long getCostMs() {
        return costMs;
    }

    public void setCostMs(long costMs) {
        this.costMs = costMs;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
