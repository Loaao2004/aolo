package com.aolo.agent.kb;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RAG 评测集回归：用 classpath 中全部知识库 Markdown 切块后离线跑评测，
 * 校验 Recall@3、负例误召回与评测集本身的可解析性（不依赖数据库）。
 */
class KbEvaluationTest {

    private static final int TOP_K = 3;
    private static final double MIN_SCORE = 0.9;

    private static List<KbEvaluationService.EvalCase> loadCases() throws Exception {
        try (InputStream in = new ClassPathResource(KbEvaluationService.CASES_PATH).getInputStream()) {
            return new ObjectMapper().readValue(in, new TypeReference<List<KbEvaluationService.EvalCase>>() {
            });
        }
    }

    private static KbEvaluationService.EvalSummary evaluateAll() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath*:kb/*.md");
        Arrays.sort(resources, Comparator.comparing(r -> String.valueOf(r.getFilename())));
        List<Bm25Retriever.Doc> docs = new ArrayList<>();
        List<String> sourceKeys = new ArrayList<>();
        Map<String, String> titles = new LinkedHashMap<>();
        for (Resource resource : resources) {
            String filename = resource.getFilename();
            if (filename == null) {
                continue;
            }
            String sourceKey = filename.replaceFirst("\\.md$", "");
            String raw;
            try (InputStream in = resource.getInputStream()) {
                raw = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").trim();
            }
            KnowledgeBaseService.ParsedDoc parsed = KnowledgeBaseService.parseMarkdown(raw);
            String title = parsed.title().isEmpty() ? sourceKey : parsed.title();
            titles.put(sourceKey, title);
            for (String chunk : KnowledgeBaseService.splitChunks(parsed.body())) {
                docs.add(new Bm25Retriever.Doc(title, chunk));
                sourceKeys.add(sourceKey);
            }
        }
        return KbEvaluationService.run(docs, sourceKeys, titles, loadCases(), TOP_K, MIN_SCORE);
    }

    @Test
    void evaluationMeetsRecallAndNoFalsePositiveThresholds() throws Exception {
        KbEvaluationService.EvalSummary summary = evaluateAll();
        StringBuilder report = new StringBuilder("\n===== RAG 评测报告 =====\n");
        report.append(String.format("用例 %d 条（正例 %d / 负例 %d），Recall@3=%.3f，MRR@3=%.3f，负例误召=%d%n",
                summary.cases(), summary.positiveCases(), summary.negativeCases(), summary.recallAt3(),
                summary.mrrAt3(), summary.negativeFalsePositives()));
        for (KbEvaluationService.EvalItem item : summary.items()) {
            String actual = item.hits().isEmpty() ? "无命中"
                    : item.hits().stream().map(h -> h.sourceKey() + "(" + h.score() + ")").reduce((a, b) -> a + ", " + b).orElse("");
            report.append(item.passed() ? "  [PASS] " : "  [FAIL] ")
                    .append(item.query()).append(" -> 期望 ").append(item.expected() == null ? "不命中" : item.expected())
                    .append("，实际 ").append(actual).append('\n');
        }
        System.out.println(report);

        assertTrue(summary.cases() >= 24, "评测集应不少于 24 条");
        assertTrue(summary.positiveCases() >= 20, "正例应不少于 20 条");
        assertTrue(summary.negativeCases() >= 3, "负例应不少于 3 条");
        assertTrue(summary.recallAt3() >= 0.85, "Recall@3 应不低于 0.85，实际 " + summary.recallAt3() + report);
        assertEquals(0, summary.negativeFalsePositives(), "负例不应误召回知识库片段" + report);
    }
}
