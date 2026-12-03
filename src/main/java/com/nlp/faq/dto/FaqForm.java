package com.nlp.faq.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 新增/修改 FAQ 的表单。
 */
public record FaqForm(
        @Size(max = 32, message = "编号最长 32 个字符")
        String code,
        @NotBlank(message = "问题不能为空")
        @Size(max = 500, message = "问题最长 500 个字符")
        String question,
        @NotBlank(message = "答案不能为空")
        @Size(max = 3000, message = "答案最长 3000 个字符")
        String answer,
        @Size(max = 64)
        String category,
        Boolean enabled
) {
}
