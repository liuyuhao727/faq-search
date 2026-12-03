package com.nlp.faq.nlp;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 停用词表。FAQ 检索里"怎么 / 如何 / 我 / 需要"这类词几乎出现在每个问题中，
 * 保留它们会让 BM25 的 IDF 失效（区分度趋近于 0），因此入库与查询时统一过滤。
 * <p>
 * 注意：用 List + HashSet 构造而不是 Set.of，后者遇到重复元素会直接抛异常。
 */
public final class Stopwords {

    private static final List<String> WORD_LIST = List.of(
            "的", "了", "是", "在", "和", "与", "及", "或", "有", "没有", "没", "不", "也", "就", "都", "很",
            "我", "你", "他", "她", "它", "我们", "你们", "他们", "自己", "这个", "那个", "这些", "那些",
            "怎么", "怎么样", "怎样", "如何", "什么", "哪些", "哪个", "为什么", "多少", "多久", "是否",
            "可以", "能不能", "能否", "可不可以", "需要", "应该", "要", "想", "请问", "问一下", "一下",
            "吗", "呢", "吧", "啊", "呀", "嘛", "哦", "呃", "的话", "一个", "一些", "现在", "然后", "还有",
            "以及", "如果", "因为", "所以", "但是", "而且", "并且", "对于", "关于", "通过", "进行", "方式", "办法",
            // 口语噪声词：在 FAQ 查询里出现频率高但没有区分度
            "太", "挺", "超", "特别", "有点", "比较", "啥", "咋", "俺", "咱", "呗", "还", "又", "再",
            "哪", "哪里", "在哪", "大概", "一般", "具体", "会不会", "麻烦", "帮忙", "告诉", "找谁",
            // 单字虚词：作为独立词项时几乎全是噪声（"怎么办"被切出"办"）
            "办", "弄", "搞", "点", "些"
    );

    private static final List<String> PUNCTUATION_LIST = List.of(
            "，", "。", "？", "！", "、", ";", "：", "；", ",", ".", "?", "!", ":", "\"", "'", "(", ")",
            "（", "）", "【", "】", "《", "》", "…", "—", "~", "·", " ", "\t", "\n", "\r", "/", "\\", "@", "#"
    );

    private static final Set<String> WORDS =
            Collections.unmodifiableSet(new HashSet<>(WORD_LIST));

    private static final Set<String> PUNCTUATION =
            Collections.unmodifiableSet(new HashSet<>(PUNCTUATION_LIST));

    private Stopwords() {
    }

    public static boolean isStopword(String word) {
        return WORDS.contains(word) || PUNCTUATION.contains(word);
    }

    public static boolean isPunctuation(String word) {
        return PUNCTUATION.contains(word);
    }

    public static int size() {
        return WORDS.size();
    }
}
