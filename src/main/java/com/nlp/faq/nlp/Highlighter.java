package com.nlp.faq.nlp;

import java.util.List;

/**
 * 命中词高亮：先做 HTML 转义，再把命中的查询词包成 &lt;mark&gt;。
 * 顺序不能反，否则转义会把 &lt;mark&gt; 一起转掉。
 */
public final class Highlighter {

    private Highlighter() {
    }

    public static String highlight(String raw, List<String> terms) {
        if (raw == null) {
            return "";
        }
        String escaped = escape(raw);
        if (terms == null || terms.isEmpty()) {
            return escaped;
        }
        String result = escaped;
        for (String term : terms) {
            if (term == null || term.isBlank()) {
                continue;
            }
            String safeTerm = escape(term);
            if (safeTerm.isEmpty()) {
                continue;
            }
            result = result.replace(safeTerm, "<mark>" + safeTerm + "</mark>");
        }
        // 避免嵌套 mark：<mark><mark>x</mark></mark> -> <mark>x</mark>
        return result.replace("<mark><mark>", "<mark>").replace("</mark></mark>", "</mark>");
    }

    public static String escape(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
