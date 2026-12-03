package com.nlp.faq.nlp;

import org.apache.lucene.analysis.Analyzer;

/**
 * 基于 HanLP 分词的 Lucene 分析器。
 */
public final class HanLpAnalyzer extends Analyzer {

    private final HanLpSegmenter segmenter;

    public HanLpAnalyzer(HanLpSegmenter segmenter) {
        this.segmenter = segmenter;
    }

    @Override
    protected TokenStreamComponents createComponents(String fieldName) {
        return new TokenStreamComponents(new HanLpTokenizer(segmenter));
    }
}
