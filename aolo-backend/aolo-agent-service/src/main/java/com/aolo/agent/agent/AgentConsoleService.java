package com.aolo.agent.agent;

import com.aolo.agent.config.AgentProperties;
import com.aolo.agent.kb.KbEvaluationService;
import com.aolo.agent.kb.KnowledgeBaseService;
import com.aolo.agent.kb.RagHit;
import com.aolo.agent.provider.ProviderHealth;
import com.aolo.agent.provider.ProviderHealthTracker;
import com.aolo.agent.provider.ProviderService;
import com.aolo.agent.provider.ProviderView;
import com.aolo.agent.tools.ToolExecutor;
import com.aolo.agent.web.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台端智能客服控制台：Agent 运行总览指标聚合、知识库查看/在线编辑/重建索引/检索测试与 RAG 评测。
 */
@Slf4j
@Service
public class AgentConsoleService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final AgentRepository agentRepository;
    private final ProviderService providerService;
    private final ProviderHealthTracker healthTracker;
    private final ToolExecutor toolExecutor;
    private final KnowledgeBaseService knowledgeBaseService;
    private final KbEvaluationService evaluationService;
    private final AgentProperties properties;
    private final ObjectMapper objectMapper;

    public AgentConsoleService(@Qualifier("agentJdbcTemplate") JdbcTemplate jdbc, AgentRepository agentRepository,
                               ProviderService providerService, ProviderHealthTracker healthTracker,
                               ToolExecutor toolExecutor, KnowledgeBaseService knowledgeBaseService,
                               KbEvaluationService evaluationService, AgentProperties properties,
                               ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.agentRepository = agentRepository;
        this.providerService = providerService;
        this.healthTracker = healthTracker;
        this.toolExecutor = toolExecutor;
        this.knowledgeBaseService = knowledgeBaseService;
        this.evaluationService = evaluationService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    // ==================== 运行总览 ====================

    public AgentConsoleDtos.Overview overview() {
        List<ProviderView> providers = providerService.list();
        int enabledProviders = (int) providers.stream().filter(ProviderView::enabled).count();

        long conversationTotal = count("SELECT COUNT(*) FROM agent_conversation");
        long conversationsToday = count("SELECT COUNT(*) FROM agent_conversation WHERE created_at >= CURDATE()");
        long messageTotal = count("SELECT COUNT(*) FROM agent_message WHERE role <> 'TOOL'");
        long messagesToday = count("SELECT COUNT(*) FROM agent_message WHERE role <> 'TOOL' AND created_at >= CURDATE()");
        long waitingCount = count("SELECT COUNT(*) FROM agent_conversation WHERE status = 'WAITING_HUMAN'");
        long servingCount = count("SELECT COUNT(*) FROM agent_conversation WHERE status = 'HUMAN_SERVING'");
        long assistantCount = count("SELECT COUNT(*) FROM agent_message WHERE role = 'ASSISTANT'");
        Long avgLatencyMs = queryNullableLong(
                "SELECT ROUND(AVG(latency_ms)) FROM agent_message WHERE role = 'ASSISTANT' AND latency_ms IS NOT NULL AND latency_ms > 0");
        long promptTokens = count("SELECT COALESCE(SUM(prompt_tokens), 0) FROM agent_message");
        long completionTokens = count("SELECT COALESCE(SUM(completion_tokens), 0) FROM agent_message");
        long toolCallCount = count("SELECT COUNT(*) FROM agent_message WHERE role = 'TOOL'");
        long ragReplyCount = count("SELECT COUNT(*) FROM agent_message WHERE role = 'ASSISTANT' AND rag_sources_json IS NOT NULL");

        List<AgentConsoleDtos.ToolStat> toolStats = jdbc.query(
                "SELECT tool_name, COUNT(*) AS c FROM agent_message WHERE role = 'TOOL' AND tool_name IS NOT NULL "
                        + "GROUP BY tool_name ORDER BY c DESC, tool_name ASC LIMIT 10",
                (rs, rowNum) -> new AgentConsoleDtos.ToolStat(rs.getString("tool_name"), rs.getLong("c")));
        List<AgentConsoleDtos.RagStat> ragStats = ragSourceStats();
        List<AgentConsoleDtos.WaitingItem> waiting = jdbc.query(
                "SELECT conversation_no, buyer_id, guest_id, title, status, human_agent_name, handoff_requested_at, updated_at "
                        + "FROM agent_conversation WHERE status IN ('WAITING_HUMAN', 'HUMAN_SERVING') "
                        + "ORDER BY (status = 'WAITING_HUMAN') DESC, handoff_requested_at DESC, id DESC LIMIT 5",
                (rs, rowNum) -> {
                    long buyerId = rs.getLong("buyer_id");
                    Long bid = rs.wasNull() ? null : buyerId;
                    return new AgentConsoleDtos.WaitingItem(
                            rs.getString("conversation_no"),
                            bid != null ? "BUYER" : "GUEST",
                            bid,
                            rs.getString("guest_id"),
                            rs.getString("title"),
                            fmt(rs.getTimestamp("handoff_requested_at")),
                            fmt(rs.getTimestamp("updated_at")),
                            rs.getString("status"),
                            rs.getString("human_agent_name"));
                });
        List<AgentDtos.PlatformConversationItem> recent = agentRepository.listConversations(null, null, 0, 5).stream()
                .map(row -> toPlatformItem(row.conversation(), row.messageCount()))
                .toList();

        // 用户反馈闭环
        long feedbackUp = count("SELECT COUNT(*) FROM agent_message WHERE role = 'ASSISTANT' AND feedback = 1");
        long feedbackDown = count("SELECT COUNT(*) FROM agent_message WHERE role = 'ASSISTANT' AND feedback = -1");
        Double feedbackRate = (feedbackUp + feedbackDown) == 0 ? null
                : Math.round(feedbackUp * 1000.0 / (feedbackUp + feedbackDown)) / 10.0;
        List<AgentConsoleDtos.NegativeFeedbackItem> negativeFeedbacks = negativeFeedbacks();
        List<AgentConsoleDtos.FeedbackReasonStat> feedbackReasonStats = feedbackReasonStats();

        // RAG 未命中提问
        long ragMissCount = count("SELECT COUNT(*) FROM agent_rag_miss");
        List<AgentConsoleDtos.RagMissStat> ragMissTop = ragMissTop();

        // 厂商健康度与熔断
        List<AgentConsoleDtos.ProviderHealthView> providerHealth = new ArrayList<>(providers.size());
        for (ProviderView p : providers) {
            ProviderHealth h = healthTracker.health(p.id());
            providerHealth.add(new AgentConsoleDtos.ProviderHealthView(
                    p.id(), p.name(), p.model(), p.enabled(), p.weight(),
                    h.successCount(), h.failureCount(), h.avgLatencyMs(), h.consecutiveFailures(),
                    h.breakerOpen(), h.cooldownRemainingMs(), h.lastError(), h.lastErrorAt()));
        }

        return new AgentConsoleDtos.Overview(
                providers.size(),
                enabledProviders,
                providers,
                conversationTotal,
                conversationsToday,
                messageTotal,
                messagesToday,
                waitingCount,
                waiting,
                assistantCount,
                avgLatencyMs,
                promptTokens,
                completionTokens,
                toolCallCount,
                toolStats,
                ragReplyCount,
                ragStats,
                knowledgeBaseService.documentCount(),
                knowledgeBaseService.chunkCount(),
                properties.isMcpEnabled(),
                properties.isRagEnabled(),
                toolExecutor.mcpToolDefinitions().size(),
                properties.getRagTopK(),
                properties.getRagMinScore(),
                recent,
                feedbackUp,
                feedbackDown,
                feedbackRate,
                negativeFeedbacks,
                ragMissCount,
                ragMissTop,
                providerHealth,
                properties.getProviderFailureThreshold(),
                properties.getProviderCooldownSeconds(),
                feedbackReasonStats,
                servingCount);
    }

    // ==================== 近 N 天趋势 ====================

    /**
     * 近 N 天（默认 7 天，最多 30 天）按天聚合的会话 / 消息 / 助手回复 / 工具调用 / Token 趋势，无数据的日期补 0。
     */
    public AgentConsoleDtos.Trend trend(int days) {
        int span = days <= 0 ? 7 : Math.min(30, days);
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(span - 1L);
        Timestamp from = Timestamp.valueOf(start.atStartOfDay());
        Map<LocalDate, Long> conversations = countByDay(
                "SELECT DATE(created_at) AS d, COUNT(*) AS c FROM agent_conversation WHERE created_at >= ? GROUP BY DATE(created_at)", from);
        Map<LocalDate, Long> messages = countByDay(
                "SELECT DATE(created_at) AS d, COUNT(*) AS c FROM agent_message WHERE role <> 'TOOL' AND created_at >= ? GROUP BY DATE(created_at)", from);
        Map<LocalDate, Long> assistantReplies = countByDay(
                "SELECT DATE(created_at) AS d, COUNT(*) AS c FROM agent_message WHERE role = 'ASSISTANT' AND created_at >= ? GROUP BY DATE(created_at)", from);
        Map<LocalDate, Long> toolCalls = countByDay(
                "SELECT DATE(created_at) AS d, COUNT(*) AS c FROM agent_message WHERE role = 'TOOL' AND created_at >= ? GROUP BY DATE(created_at)", from);
        Map<LocalDate, Long> tokens = countByDay(
                "SELECT DATE(created_at) AS d, COALESCE(SUM(COALESCE(prompt_tokens, 0) + COALESCE(completion_tokens, 0)), 0) AS c "
                        + "FROM agent_message WHERE created_at >= ? GROUP BY DATE(created_at)", from);
        List<AgentConsoleDtos.TrendPoint> points = new ArrayList<>(span);
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            points.add(new AgentConsoleDtos.TrendPoint(
                    day.toString(),
                    day.format(DateTimeFormatter.ofPattern("MM-dd")),
                    conversations.getOrDefault(day, 0L),
                    messages.getOrDefault(day, 0L),
                    assistantReplies.getOrDefault(day, 0L),
                    toolCalls.getOrDefault(day, 0L),
                    tokens.getOrDefault(day, 0L)));
        }
        return new AgentConsoleDtos.Trend(span, points);
    }

    private Map<LocalDate, Long> countByDay(String sql, Timestamp from) {
        Map<LocalDate, Long> result = new HashMap<>();
        try {
            jdbc.query(sql, rs -> {
                Date date = rs.getDate("d");
                if (date != null) {
                    result.put(date.toLocalDate(), rs.getLong("c"));
                }
            }, from);
        } catch (Exception e) {
            log.warn("按天趋势统计失败: {}", e.getMessage());
        }
        return result;
    }

    private List<AgentConsoleDtos.RagStat> ragSourceStats() {
        try {
            List<String> rows = jdbc.queryForList(
                    "SELECT rag_sources_json FROM agent_message WHERE role = 'ASSISTANT' AND rag_sources_json IS NOT NULL",
                    String.class);
            Map<String, Long> counts = new HashMap<>();
            for (String raw : rows) {
                try {
                    JsonNode array = objectMapper.readTree(raw);
                    if (!array.isArray()) {
                        continue;
                    }
                    for (JsonNode node : array) {
                        String title = node.path("title").asText("");
                        if (!title.isBlank()) {
                            counts.merge(title, 1L, Long::sum);
                        }
                    }
                } catch (Exception ignored) {
                    // 跳过格式异常的历史记录
                }
            }
            List<Map.Entry<String, Long>> entries = new ArrayList<>(counts.entrySet());
            entries.sort(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                    .thenComparing(Map.Entry.comparingByKey()));
            List<AgentConsoleDtos.RagStat> stats = new ArrayList<>();
            for (Map.Entry<String, Long> entry : entries) {
                if (stats.size() >= 8) {
                    break;
                }
                stats.add(new AgentConsoleDtos.RagStat(entry.getKey(), entry.getValue()));
            }
            return stats;
        } catch (Exception e) {
            log.warn("统计 RAG 来源命中失败: {}", e.getMessage());
            return List.of();
        }
    }

    private List<AgentConsoleDtos.RagMissStat> ragMissTop() {
        try {
            return jdbc.query(
                    "SELECT query, COUNT(*) AS c, MAX(created_at) AS last_at FROM agent_rag_miss "
                            + "GROUP BY query ORDER BY c DESC, last_at DESC LIMIT 8",
                    (rs, rowNum) -> new AgentConsoleDtos.RagMissStat(
                            rs.getString("query"), rs.getLong("c"), fmt(rs.getTimestamp("last_at"))));
        } catch (Exception e) {
            log.warn("查询 RAG 未命中提问失败: {}", e.getMessage());
            return List.of();
        }
    }

    private List<AgentConsoleDtos.NegativeFeedbackItem> negativeFeedbacks() {
        try {
            return jdbc.query(
                    "SELECT m.id, m.content, m.provider_name, m.created_at, m.feedback_reason, c.conversation_no, c.title AS conversation_title, "
                            + "(SELECT u.content FROM agent_message u WHERE u.conversation_id = m.conversation_id "
                            + " AND u.role = 'USER' AND u.id < m.id ORDER BY u.id DESC LIMIT 1) AS question "
                            + "FROM agent_message m JOIN agent_conversation c ON c.id = m.conversation_id "
                            + "WHERE m.role = 'ASSISTANT' AND m.feedback = -1 "
                            + "ORDER BY COALESCE(m.feedback_at, m.created_at) DESC, m.id DESC LIMIT 8",
                    (rs, rowNum) -> new AgentConsoleDtos.NegativeFeedbackItem(
                            rs.getLong("id"),
                            rs.getString("conversation_no"),
                            rs.getString("conversation_title"),
                            rs.getString("question"),
                            rs.getString("content"),
                            rs.getString("provider_name"),
                            fmt(rs.getTimestamp("created_at")),
                            rs.getString("feedback_reason"),
                            FeedbackReasons.labelOf(rs.getString("feedback_reason"))));
        } catch (Exception e) {
            log.warn("查询点踩回答失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 点踩原因分布（答非所问 / 信息不准 / 没查到 / 其他 / 未选原因），按数量倒序。 */
    private List<AgentConsoleDtos.FeedbackReasonStat> feedbackReasonStats() {
        try {
            List<AgentConsoleDtos.FeedbackReasonStat> stats = new ArrayList<>();
            jdbc.query(
                    "SELECT COALESCE(feedback_reason, 'UNSPECIFIED') AS reason, COUNT(*) AS c FROM agent_message "
                            + "WHERE role = 'ASSISTANT' AND feedback = -1 "
                            + "GROUP BY COALESCE(feedback_reason, 'UNSPECIFIED') ORDER BY c DESC, reason ASC",
                    rs -> {
                        String reason = rs.getString("reason");
                        String label = FeedbackReasons.UNSPECIFIED.equals(reason) ? "未选原因" : FeedbackReasons.labelOf(reason);
                        stats.add(new AgentConsoleDtos.FeedbackReasonStat(reason, label == null ? reason : label, rs.getLong("c")));
                    });
            return stats;
        } catch (Exception e) {
            log.warn("统计点踩原因失败: {}", e.getMessage());
            return List.of();
        }
    }

    // ==================== 知识库 ====================

    public AgentConsoleDtos.KbDocumentList kbDocuments() {
        List<Map<String, Object>> rows = knowledgeBaseService.listDocuments();
        List<AgentConsoleDtos.KbDocumentView> docs = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            docs.add(new AgentConsoleDtos.KbDocumentView(
                    ((Number) row.get("id")).longValue(),
                    String.valueOf(row.get("source_key")),
                    String.valueOf(row.get("title")),
                    String.valueOf(row.get("category")),
                    str(row.get("source_type"), KnowledgeBaseService.SOURCE_BUILTIN),
                    toFlag(row.get("manual_edited")),
                    ((Number) row.get("chunk_count")).intValue(),
                    fmt(row.get("updated_at"))));
        }
        return new AgentConsoleDtos.KbDocumentList(docs, docs.size(), knowledgeBaseService.chunkCount());
    }

    public List<AgentConsoleDtos.KbChunkView> kbChunks(long documentId) {
        long exists = count("SELECT COUNT(*) FROM agent_kb_document WHERE id = ?", documentId);
        if (exists == 0) {
            throw new BizException(404, "知识库文档不存在");
        }
        List<Map<String, Object>> rows = knowledgeBaseService.listChunks(documentId);
        List<AgentConsoleDtos.KbChunkView> chunks = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            chunks.add(new AgentConsoleDtos.KbChunkView(
                    ((Number) row.get("id")).longValue(),
                    ((Number) row.get("document_id")).longValue(),
                    ((Number) row.get("chunk_index")).intValue(),
                    String.valueOf(row.get("title")),
                    String.valueOf(row.get("content")),
                    ((Number) row.get("char_count")).intValue()));
        }
        return chunks;
    }

    public AgentConsoleDtos.KbDocumentDetail kbDocument(long documentId) {
        return toKbDetail(knowledgeBaseService.documentDetail(documentId));
    }

    public AgentConsoleDtos.KbDocumentDetail kbCreate(String title, String category, String content) {
        long id = knowledgeBaseService.createCustomDocument(title, category, content);
        return kbDocument(id);
    }

    public AgentConsoleDtos.KbDocumentDetail kbUpdate(long documentId, String title, String category, String content) {
        knowledgeBaseService.updateDocument(documentId, title, category, content);
        return kbDocument(documentId);
    }

    public AgentConsoleDtos.KbDocumentDetail kbReset(long documentId) {
        try {
            knowledgeBaseService.resetBuiltinDocument(documentId);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(500, "恢复默认失败：" + e.getMessage());
        }
        return kbDocument(documentId);
    }

    public void kbDelete(long documentId) {
        knowledgeBaseService.deleteCustomDocument(documentId);
    }

    public AgentConsoleDtos.KbReindexResult kbReindex() {
        try {
            KnowledgeBaseService.IngestSummary summary = knowledgeBaseService.ingest();
            return new AgentConsoleDtos.KbReindexResult(
                    summary.updatedDocuments(), summary.removedDocuments(), summary.skippedManual(),
                    summary.totalDocuments(), summary.totalChunks(), LocalDateTime.now().format(FMT));
        } catch (Exception e) {
            throw new BizException(500, "重建索引失败：" + e.getMessage());
        }
    }

    public AgentConsoleDtos.KbEvalResult kbEval() {
        KbEvaluationService.EvalSummary summary = evaluationService.evaluate();
        List<AgentConsoleDtos.KbEvalItem> items = new ArrayList<>();
        for (KbEvaluationService.EvalItem item : summary.items()) {
            List<AgentConsoleDtos.KbEvalHit> hits = new ArrayList<>();
            for (KbEvaluationService.EvalHit hit : item.hits()) {
                hits.add(new AgentConsoleDtos.KbEvalHit(hit.sourceKey(), hit.title(), hit.score()));
            }
            items.add(new AgentConsoleDtos.KbEvalItem(item.query(), item.expected(), item.expectedTitle(),
                    item.negative(), item.passed(), item.terms(), hits));
        }
        return new AgentConsoleDtos.KbEvalResult(summary.cases(), summary.positiveCases(), summary.negativeCases(),
                summary.positiveHits(), summary.recallAt3(), summary.mrrAt3(), summary.negativeFalsePositives(),
                summary.topK(), summary.minScore(), summary.evaluatedAt(), items);
    }

    public AgentConsoleDtos.KbSearchResult kbSearch(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            throw new BizException(400, "请输入检索测试问题");
        }
        if (query.length() > 200) {
            throw new BizException(400, "检索问题过长，最多 200 字");
        }
        List<String> terms = knowledgeBaseService.extractTerms(query);
        List<RagHit> hits = knowledgeBaseService.retrieve(query);
        List<AgentConsoleDtos.KbSearchHit> hitViews = hits.stream()
                .map(hit -> new AgentConsoleDtos.KbSearchHit(hit.title(), hit.score(), hit.content()))
                .toList();
        return new AgentConsoleDtos.KbSearchResult(query, terms, properties.getRagTopK(), properties.getRagMinScore(), hitViews);
    }

    private AgentConsoleDtos.KbDocumentDetail toKbDetail(Map<String, Object> row) {
        return new AgentConsoleDtos.KbDocumentDetail(
                ((Number) row.get("id")).longValue(),
                String.valueOf(row.get("source_key")),
                String.valueOf(row.get("title")),
                String.valueOf(row.get("category")),
                str(row.get("source_type"), KnowledgeBaseService.SOURCE_BUILTIN),
                toFlag(row.get("manual_edited")),
                ((Number) row.get("chunk_count")).intValue(),
                fmt(row.get("updated_at")),
                row.get("content") == null ? "" : String.valueOf(row.get("content")));
    }

    // ==================== 辅助 ====================

    private long count(String sql, Object... args) {
        try {
            Number value = jdbc.queryForObject(sql, Number.class, args);
            return value == null ? 0L : value.longValue();
        } catch (Exception e) {
            log.warn("统计查询失败: {} ({})", sql, e.getMessage());
            return 0L;
        }
    }

    private Long queryNullableLong(String sql) {
        try {
            Number value = jdbc.queryForObject(sql, Number.class);
            return value == null ? null : value.longValue();
        } catch (Exception e) {
            return null;
        }
    }

    private AgentDtos.PlatformConversationItem toPlatformItem(Conversation c, long messageCount) {
        boolean buyer = c.getBuyerId() != null;
        return new AgentDtos.PlatformConversationItem(c.getConversationNo(), buyer ? "BUYER" : "GUEST",
                c.getBuyerId(), c.getGuestId(), c.getTitle(), c.getStatus(),
                formatLocal(c.getHandoffRequestedAt()), messageCount, c.getLastProviderName(), formatLocal(c.getUpdatedAt()),
                c.getHumanAgentName(), formatLocal(c.getHumanStartedAt()));
    }

    private static String str(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static boolean toFlag(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        return "1".equals(String.valueOf(value)) || "true".equalsIgnoreCase(String.valueOf(value));
    }

    private static String formatLocal(LocalDateTime time) {
        return time == null ? null : time.format(FMT);
    }

    private static String fmt(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime().format(FMT);
    }

    private static String fmt(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().format(FMT);
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.format(FMT);
        }
        return String.valueOf(value);
    }
}
