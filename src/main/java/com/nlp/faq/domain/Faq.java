package com.nlp.faq.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * FAQ 知识库条目。code 是稳定的业务编号（如 JW001），评测集按它标注标准答案，
 * 避免数据库自增 id 重建后失效。
 */
@Entity
@Table(name = "faq", indexes = {
        @Index(name = "idx_faq_category", columnList = "category"),
        @Index(name = "idx_faq_code", columnList = "faq_code")
})
public class Faq {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "faq_code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 500)
    private String question;

    @Column(nullable = false, length = 3000)
    private String answer;

    @Column(length = 64)
    private String category;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    public Faq() {
    }

    public Faq(String code, String question, String answer, String category) {
        this.code = code;
        this.question = question;
        this.answer = answer;
        this.category = category;
    }

    /** 用于建立索引的全文，题目权重更高，因此分开存放。 */
    public String toIndexText() {
        return question + " " + answer;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
