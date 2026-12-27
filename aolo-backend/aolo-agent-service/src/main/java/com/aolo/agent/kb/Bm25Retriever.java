package com.aolo.agent.kb;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 轻量中文检索：领域词典抽取查询词 + BM25 打分。
 * 不依赖向量库与外部 embedding 服务；查询未包含领域词时返回空，避免规则类知识被无关问题误召回。
 */
public final class Bm25Retriever {

    private static final double K1 = 1.2;
    private static final double B = 0.75;

    /** 领域词典：按长度降序优先匹配，避免“人工客服”被拆成“人工”。 */
    private static final List<String> DOMAIN_TERMS = List.of(
            // 4 字及以上词组
            "智能客服", "人工客服", "退货退款", "退款到账", "平台介入", "收货地址", "取消订单", "支付失败",
            "商品评价", "平台客服", "聊天记录", "常见问题",
            // 3 字词组
            "优惠券", "转人工", "验证码", "仅退款", "购物车", "收银台", "待支付", "有效期",
            // 2 字词组
            "秒杀", "库存", "限购", "门槛", "领券", "售后", "退款", "退货", "发货", "物流",
            "签收", "订单", "支付", "结算", "下单", "人工", "客服", "账号", "安全", "隐私",
            "密码", "仲裁", "商家", "规则", "到账", "活动", "发票", "运费", "配送", "评价",
            "收藏", "注册", "登录", "取消", "优惠", "公告", "投诉", "拒收", "纠纷"
    );

    private Bm25Retriever() {
    }

    public record Doc(String title, String content) {
    }

    public record Hit(int index, double score) {
    }

    /**
     * 从查询中抽取领域词：最长优先、命中片段不重复计入；同时保留 2 位以上英文/数字词。
     */
    public static List<String> extractQueryTerms(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String text = query.toLowerCase();
        boolean[] covered = new boolean[text.length()];
        Set<String> terms = new LinkedHashSet<>();
        for (String term : DOMAIN_TERMS) {
            int from = 0;
            while (from <= text.length() - term.length()) {
                int idx = text.indexOf(term, from);
                if (idx < 0) {
                    break;
                }
                boolean overlap = false;
                for (int i = idx; i < idx + term.length(); i++) {
                    if (covered[i]) {
                        overlap = true;
                        break;
                    }
                }
                if (!overlap) {
                    terms.add(term);
                    for (int i = idx; i < idx + term.length(); i++) {
                        covered[i] = true;
                    }
                }
                from = idx + term.length();
            }
        }
        // 英文/数字关键词（例如 sku、refund）直接保留
        StringBuilder ascii = new StringBuilder();
        for (int i = 0; i <= text.length(); i++) {
            char c = i < text.length() ? text.charAt(i) : ' ';
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                ascii.append(c);
            } else {
                if (ascii.length() >= 2 && !covered[Math.max(0, i - 1)]) {
                    terms.add(ascii.toString());
                }
                ascii.setLength(0);
            }
        }
        return new ArrayList<>(terms);
    }

    public static List<Hit> rank(String query, List<Doc> docs, int topK, double minScore) {
        if (docs == null || docs.isEmpty() || topK <= 0) {
            return List.of();
        }
        List<String> terms = extractQueryTerms(query);
        if (terms.isEmpty()) {
            return List.of();
        }
        int n = docs.size();
        int[] docLens = new int[n];
        String[] titles = new String[n];
        String[] contents = new String[n];
        int totalLen = 0;
        for (int i = 0; i < n; i++) {
            Doc doc = docs.get(i);
            titles[i] = doc.title() == null ? "" : doc.title();
            contents[i] = doc.content() == null ? "" : doc.content();
            docLens[i] = Math.max(1, contents[i].length() + titles[i].length() * 2);
            totalLen += docLens[i];
        }
        double avgLen = Math.max(1.0, (double) totalLen / n);

        List<Hit> hits = new ArrayList<>();
        double normalizer = Math.sqrt(terms.size());
        for (int i = 0; i < n; i++) {
            double score = 0;
            for (String term : terms) {
                int tfContent = countOccurrences(contents[i], term);
                int tfTitle = countOccurrences(titles[i], term) * 2;
                int tf = tfContent + tfTitle;
                if (tf == 0) {
                    continue;
                }
                int df = 0;
                for (int j = 0; j < n; j++) {
                    if (countOccurrences(contents[j], term) + countOccurrences(titles[j], term) > 0) {
                        df++;
                    }
                }
                double idf = Math.log(1.0 + (n - df + 0.5) / (df + 0.5));
                double denom = tf + K1 * (1 - B + B * docLens[i] / avgLen);
                score += idf * (tf * (K1 + 1)) / denom;
            }
            double normalized = score / normalizer;
            if (normalized > 0 && normalized >= minScore) {
                hits.add(new Hit(i, Math.round(normalized * 1000) / 1000.0));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed().thenComparingInt(Hit::index));
        if (hits.size() > topK) {
            return new ArrayList<>(hits.subList(0, topK));
        }
        return hits;
    }

    static int countOccurrences(String text, String term) {
        if (text == null || term == null || term.isEmpty()) {
            return 0;
        }
        int count = 0;
        int from = 0;
        while (true) {
            int idx = text.indexOf(term, from);
            if (idx < 0) {
                break;
            }
            count++;
            from = idx + term.length();
        }
        return count;
    }
}
