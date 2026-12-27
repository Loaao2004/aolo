package com.aolo.agent.agent;

import com.aolo.agent.config.AgentProperties;
import com.aolo.agent.kb.KnowledgeBaseService;
import com.aolo.agent.kb.RagHit;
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

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台端智能客服控制台：Agent 运行总览指标聚合、知识库文档/分块查看与检索测试。
 */
@Slf4j
@Service
public class AgentConsoleService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final AgentRepository agentRepository;
    private final ProviderService providerService;
    private final ToolExecutor toolExecutor;
    private final KnowledgeBaseService knowledgeBaseService;
    private final AgentProperties properties;
    private final ObjectMapper objectMapper;

    public AgentConsoleService(@Qualifier("agentJdbcTemplate") JdbcTemplate jdbc, AgentRepository agentRepository,
                               ProviderService providerService, ToolExecutor toolExecutor,
                               KnowledgeBaseService knowledgeBaseService, AgentProperties properties,
                               ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.agentRepository = agentRepository;
        this.providerService = providerService;
        this.toolExecutor = toolExecutor;
        this.knowledgeBaseService = knowledgeBaseService;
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
                "SELECT conversation_no, buyer_id, guest_id, title, handoff_requested_at, updated_at "
                        + "FROM agent_conversation WHERE status = 'WAITING_HUMAN' "
                        + "ORDER BY handoff_requested_at DESC, id DESC LIMIT 5",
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
                            fmt(rs.getTimestamp("updated_at")));
                });
        List<AgentDtos.PlatformConversationItem> recent = agentRepository.listConversations(null, null, 0, 5).stream()
                .map(row -> toPlatformItem(row.conversation(), row.messageCount()))
                .toList();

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
                recent);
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
                formatLocal(c.getHandoffRequestedAt()), messageCount, c.getLastProviderName(), formatLocal(c.getUpdatedAt()));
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
