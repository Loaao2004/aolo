package com.aolo.agent.kb;

import com.aolo.agent.config.AgentProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RAG 评测：用固定评测集（问题 → 期望命中文档 / 负例）量化召回效果——Recall@3、MRR@3 与负例误召回。
 * 评测口径与线上检索一致（领域词典 + BM25 + 相同 TopK 与分数阈值）。
 */
@Slf4j
@Service
public class KbEvaluationService {

    public static final String CASES_PATH = "kb-eval/cases.json";
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public record EvalCase(String query, String expected, String note) {
    }

    public record EvalHit(String sourceKey, String title, double score) {
    }

    public record EvalItem(String query, String expected, String expectedTitle, boolean negative, boolean passed,
                           List<String> terms, List<EvalHit> hits) {
    }

    public record EvalSummary(int cases, int positiveCases, int negativeCases, int positiveHits, double recallAt3,
                              double mrrAt3, int negativeFalsePositives, int topK, double minScore,
                              String evaluatedAt, List<EvalItem> items) {
    }

    private final JdbcTemplate jdbc;
    private final AgentProperties properties;
    private final ObjectMapper objectMapper;

    public KbEvaluationService(@Qualifier("agentJdbcTemplate") JdbcTemplate jdbc, AgentProperties properties,
                               ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** 读取当前库中的全部分块（含所属文档 source_key），使用线上参数执行评测。 */
    public EvalSummary evaluate() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT d.source_key, d.title, c.content FROM agent_kb_chunk c "
                        + "JOIN agent_kb_document d ON d.id = c.document_id ORDER BY c.id ASC");
        List<Bm25Retriever.Doc> docs = new ArrayList<>(rows.size());
        List<String> sourceKeys = new ArrayList<>(rows.size());
        Map<String, String> titles = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String key = String.valueOf(row.get("source_key"));
            String title = String.valueOf(row.get("title"));
            docs.add(new Bm25Retriever.Doc(title, String.valueOf(row.get("content"))));
            sourceKeys.add(key);
            titles.putIfAbsent(key, title);
        }
        return run(docs, sourceKeys, titles, loadCases(), properties.getRagTopK(), properties.getRagMinScore());
    }

    public List<EvalCase> loadCases() {
        try (InputStream in = new ClassPathResource(CASES_PATH).getInputStream()) {
            List<EvalCase> cases = objectMapper.readValue(in, new TypeReference<List<EvalCase>>() {
            });
            return cases == null ? List.of() : cases;
        } catch (Exception e) {
            log.warn("加载 RAG 评测集失败: {}", e.getMessage());
            return List.of();
        }
    }

    /**
     * 纯函数评测：便于用 classpath 文档在不连数据库的情况下做单元测试。
     * 正例：Top-K 结果中出现期望文档即命中，并累计 MRR；负例（expected 为空）：无任何命中才算通过。
     */
    static EvalSummary run(List<Bm25Retriever.Doc> docs, List<String> sourceKeys, Map<String, String> titles,
                           List<EvalCase> cases, int topK, double minScore) {
        int positiveCases = 0;
        int negativeCases = 0;
        int positiveHits = 0;
        int negativeFalsePositives = 0;
        double reciprocalSum = 0;
        List<EvalItem> items = new ArrayList<>();
        for (EvalCase c : cases) {
            if (c == null || c.query() == null || c.query().isBlank()) {
                continue;
            }
            boolean negative = c.expected() == null || c.expected().isBlank();
            List<String> terms = Bm25Retriever.extractQueryTerms(c.query());
            List<Bm25Retriever.Hit> ranked = Bm25Retriever.rank(c.query(), docs, topK, minScore);
            List<EvalHit> hits = new ArrayList<>();
            int rank = -1;
            for (Bm25Retriever.Hit h : ranked) {
                String key = h.index() < sourceKeys.size() ? sourceKeys.get(h.index()) : "";
                hits.add(new EvalHit(key, docs.get(h.index()).title(), h.score()));
            }
            boolean passed;
            if (negative) {
                negativeCases++;
                passed = hits.isEmpty();
                if (!passed) {
                    negativeFalsePositives++;
                }
            } else {
                positiveCases++;
                for (int i = 0; i < hits.size(); i++) {
                    if (c.expected().equals(hits.get(i).sourceKey())) {
                        rank = i + 1;
                        break;
                    }
                }
                passed = rank > 0;
                if (passed) {
                    positiveHits++;
                    reciprocalSum += 1.0 / rank;
                }
            }
            String expectedTitle = negative ? null : titles.getOrDefault(c.expected(), c.expected());
            items.add(new EvalItem(c.query(), c.expected(), expectedTitle, negative, passed, terms, hits));
        }
        double recall = positiveCases == 0 ? 0 : round3((double) positiveHits / positiveCases);
        double mrr = positiveCases == 0 ? 0 : round3(reciprocalSum / positiveCases);
        return new EvalSummary(items.size(), positiveCases, negativeCases, positiveHits, recall, mrr,
                negativeFalsePositives, topK, minScore, LocalDateTime.now().format(FMT), items);
    }

    private static double round3(double value) {
        return Math.round(value * 1000) / 1000.0;
    }
}
