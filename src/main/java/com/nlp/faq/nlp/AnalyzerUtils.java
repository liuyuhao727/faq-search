package com.nlp.faq.nlp;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 分析器工具：把任意 Analyzer 的 token 流抽成字符串列表。
 * <p>
 * 查询构造与文档建索引共用同一套分析器，保证"查询侧切分方式 == 索引侧切分方式"，
 * 这是对照实验公平性的前提。
 */
public final class AnalyzerUtils {

    private AnalyzerUtils() {
    }

    public static List<String> tokens(Analyzer analyzer, String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return result;
        }
        try (TokenStream ts = analyzer.tokenStream("text", text)) {
            CharTermAttribute att = ts.addAttribute(CharTermAttribute.class);
            ts.reset();
            while (ts.incrementToken()) {
                result.add(att.toString());
            }
            ts.end();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return result;
    }
}
