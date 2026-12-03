package com.nlp.faq.nlp;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 轻量同义词扩展。
 * <p>
 * 真正的同义词需要词向量或同义词词林，这里先用一张领域词表演示思路：
 * 用户问"一卡通丢了"，知识库里写的是"校园卡补办"，纯 BM25 一条都不命中，
 * 加上同义词后就能召回。扩展词只加在查询侧并降权（见 SearchServiceImpl），
 * 避免影响原始词的 IDF。
 */
@Component
public class SynonymExpander {

    private static final Map<String, List<String>> DICT = new LinkedHashMap<>();

    static {
        dict("一卡通", "校园卡", "饭卡");
        dict("校园卡", "一卡通");
        dict("绩点", "学分绩", "成绩", "GPA");
        dict("挂科", "不及格", "补考", "重修");
        dict("补考", "重修");
        dict("网费", "校园网", "上网", "网络");
        dict("寝室", "宿舍");
        dict("宿舍", "寝室");
        dict("借书", "借阅", "图书馆");
        dict("还书", "归还", "借阅");
        dict("保研", "推免", "免试");
        dict("四六级", "CET", "英语等级");
        dict("打印", "复印", "自助打印");
        dict("报修", "维修", "故障");
        dict("选课", "选修", "课程");
        dict("退课", "退选");
        dict("请假", "请假条", "审批");
        dict("饭堂", "食堂", "餐厅");
        dict("饭卡", "校园卡", "一卡通");
        dict("刷卡", "校园卡", "门禁");
        dict("校医院", "医务室", "医保");
        dict("自习室", "图书馆", "座位");
        dict("成绩单", "成绩", "证明");
        dict("奖学金", "助学金", "评奖");
        dict("国奖", "国家奖学金", "奖学金");
        dict("wifi", "无线", "校园网");
        dict("无线", "wifi", "校园网");
        dict("网", "校园网", "网络");
        dict("卡", "校园卡", "一卡通");
        dict("不及格", "挂科", "补考");
        dict("熄灯", "断电", "关门");
        dict("关门", "熄灯", "关门时间");
        dict("快递", "快递站", "取件");
        dict("闭馆", "开放时间", "关门");
        dict("查卷", "复核", "成绩");
        dict("续借", "借阅期限", "还书");
        dict("gpa", "绩点", "学分绩");
        dict("内网", "校内", "vpn");
        dict("丢失", "丢", "遗失");
        dict("过期", "逾期", "超期");
        dict("充钱", "充值", "圈存");
        dict("查重", "重复率", "相似度");
        dict("断电", "熄灯", "跳闸");
        // 词形归一：查询常写短词，知识库用完整词
        dict("游泳", "游泳馆", "泳池");
        dict("打印", "打印店", "复印");
        dict("体检", "体检中心", "校医院");
        // 口语简称 → 知识库正式说法（这些词的文档频率为 0，不加会直接漏召回）
        dict("国奖", "国家奖学金", "奖学金");
        dict("调换", "调宿", "换宿舍", "调整宿舍");
        dict("延迟", "卡顿", "网速", "网慢");
        dict("算错", "出错", "复核", "查卷");
        dict("挂失", "丢失", "丢", "遗失");
        dict("补办", "补卡", "重新办理");
        dict("闭馆", "开放时间", "开门", "开放", "几点关门");
    }

    private static void dict(String key, String... synonyms) {
        DICT.put(key, List.of(synonyms));
    }

    /**
     * @return 扩展出的、未出现在原始 token 中的词
     */
    public List<String> expand(List<String> tokens) {
        Set<String> extras = new LinkedHashSet<>();
        for (String token : tokens) {
            for (String synonym : DICT.getOrDefault(token, List.of())) {
                String normalized = HanLpSegmenter.normalize(synonym);
                if (!tokens.contains(normalized)) {
                    extras.add(normalized);
                }
            }
        }
        return new ArrayList<>(extras);
    }

    public Map<String, List<String>> dictionary() {
        return DICT;
    }

    /**
     * 取一个词所属的完整同义组（双向查找）。
     * <p>
     * 词典是按"正式说法 → 口语说法"组织的，比如 "丢失 → 丢/遗失"。
     * 如果只用 DICT.get("丢") 会拿不到任何东西，因为"丢"只是值不是键。
     * 生成模块要判断"这句话是不是在讲同一个概念"，必须能双向找。
     *
     * @return 包含该词本身及其所有同义词的集合（无同义词时只返回它自己）
     */
    public Set<String> groupOf(String term) {
        Set<String> group = new LinkedHashSet<>();
        if (term == null || term.isBlank()) {
            return group;
        }
        group.add(term);
        group.addAll(DICT.getOrDefault(term, List.of()));
        for (Map.Entry<String, List<String>> entry : DICT.entrySet()) {
            if (entry.getValue().contains(term)) {
                group.add(entry.getKey());
                group.addAll(entry.getValue());
            }
        }
        return group;
    }
}
