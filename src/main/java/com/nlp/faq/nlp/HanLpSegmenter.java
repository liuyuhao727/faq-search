package com.nlp.faq.nlp;

import com.hankcs.hanlp.HanLP;
import com.hankcs.hanlp.seg.common.Term;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * HanLP 分词封装。
 * <p>
 * 选择 HanLP 1.x portable 版本的原因：纯 Java、内置词典、零外部服务，
 * 打包成 jar 后在任意装有 JDK 的机器上都能跑，答辩现场不会因为环境问题翻车。
 */
@Component
public class HanLpSegmenter {

    /** 原始分词结果，保留词性与偏移，供自定义 Lucene Tokenizer 使用。 */
    public List<Term> segmentWithOffset(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return HanLP.segment(text);
    }

    /**
     * 面向检索的分词：去标点、去停用词、英文转小写。
     */
    public List<String> segment(String text) {
        List<String> result = new ArrayList<>();
        for (Term term : segmentWithOffset(text)) {
            String word = normalize(term.word);
            if (word.isEmpty() || Stopwords.isStopword(word)) {
                continue;
            }
            // 纯标点/空白直接丢弃（HanLP 词性 w 表示标点）
            if (term.nature != null && term.nature.toString().startsWith("w")) {
                continue;
            }
            result.add(word);
        }
        return result;
    }

    public static String normalize(String word) {
        if (word == null) {
            return "";
        }
        return word.trim().toLowerCase();
    }
}
