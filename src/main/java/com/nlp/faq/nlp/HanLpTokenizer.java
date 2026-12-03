package com.nlp.faq.nlp;

import com.hankcs.hanlp.seg.common.Term;
import org.apache.lucene.analysis.Tokenizer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.analysis.tokenattributes.OffsetAttribute;
import org.apache.lucene.analysis.tokenattributes.PositionIncrementAttribute;

import java.io.IOException;
import java.io.Reader;
import java.util.List;

/**
 * 把 HanLP 的分词结果包装成 Lucene 的 Token 流。
 * <p>
 * Lucene 自带的 StandardAnalyzer 对中文只能按单字切分，SmartChineseAnalyzer 的
 * 词典又偏小。这里直接用 HanLP 的切词结果做 token，等于把"中文分词"这一环节
 * 真正接进了倒排索引流程，也是本项目的核心改造点。
 */
public final class HanLpTokenizer extends Tokenizer {

    private final HanLpSegmenter segmenter;

    private final CharTermAttribute termAtt = addAttribute(CharTermAttribute.class);
    private final OffsetAttribute offsetAtt = addAttribute(OffsetAttribute.class);
    private final PositionIncrementAttribute posIncAtt = addAttribute(PositionIncrementAttribute.class);

    private List<Term> terms;
    private int index;
    private int textLength;

    public HanLpTokenizer(HanLpSegmenter segmenter) {
        this.segmenter = segmenter;
    }

    @Override
    public boolean incrementToken() throws IOException {
        if (terms == null) {
            loadTerms();
        }
        while (index < terms.size()) {
            Term term = terms.get(index++);
            String word = HanLpSegmenter.normalize(term.word);
            if (word.isEmpty() || Stopwords.isStopword(word)) {
                continue;
            }
            if (term.nature != null && term.nature.toString().startsWith("w")) {
                continue;
            }
            clearAttributes();
            termAtt.setEmpty().append(word);
            offsetAtt.setOffset(correctOffset(term.offset),
                    correctOffset(Math.min(term.offset + term.word.length(), textLength)));
            posIncAtt.setPositionIncrement(1);
            return true;
        }
        return false;
    }

    private void loadTerms() throws IOException {
        String text = readAll(input);
        this.textLength = text.length();
        this.terms = segmenter.segmentWithOffset(text);
        this.index = 0;
    }

    @Override
    public void reset() throws IOException {
        super.reset();
        this.terms = null;
        this.index = 0;
        this.textLength = 0;
    }

    private static String readAll(Reader reader) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buffer = new char[2048];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            sb.append(buffer, 0, read);
        }
        return sb.toString();
    }
}
