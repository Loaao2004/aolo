package com.aolo.agent.agent;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * agent_conversation / agent_message 数据访问（JdbcTemplate）。
 */
@Repository
public class AgentRepository {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final RowMapper<Conversation> CONV_MAPPER = (rs, rowNum) -> {
        Conversation c = new Conversation();
        c.setId(rs.getLong("id"));
        c.setConversationNo(rs.getString("conversation_no"));
        long buyerId = rs.getLong("buyer_id");
        c.setBuyerId(rs.wasNull() ? null : buyerId);
        c.setGuestId(rs.getString("guest_id"));
        c.setTitle(rs.getString("title"));
        c.setStatus(rs.getString("status"));
        long providerId = rs.getLong("last_provider_id");
        c.setLastProviderId(rs.wasNull() ? null : providerId);
        c.setLastProviderName(rs.getString("last_provider_name"));
        Timestamp handoff = rs.getTimestamp("handoff_requested_at");
        c.setHandoffRequestedAt(handoff == null ? null : handoff.toLocalDateTime());
        long humanAgentId = rs.getLong("human_agent_id");
        c.setHumanAgentId(rs.wasNull() ? null : humanAgentId);
        c.setHumanAgentName(rs.getString("human_agent_name"));
        Timestamp humanStarted = rs.getTimestamp("human_started_at");
        c.setHumanStartedAt(humanStarted == null ? null : humanStarted.toLocalDateTime());
        Timestamp humanEnded = rs.getTimestamp("human_ended_at");
        c.setHumanEndedAt(humanEnded == null ? null : humanEnded.toLocalDateTime());
        c.setSummary(rs.getString("summary"));
        long summaryUntil = rs.getLong("summary_until_message_id");
        c.setSummaryUntilMessageId(rs.wasNull() ? 0L : summaryUntil);
        Timestamp summaryAt = rs.getTimestamp("summary_updated_at");
        c.setSummaryUpdatedAt(summaryAt == null ? null : summaryAt.toLocalDateTime());
        Timestamp created = rs.getTimestamp("created_at");
        Timestamp updated = rs.getTimestamp("updated_at");
        c.setCreatedAt(created == null ? null : created.toLocalDateTime());
        c.setUpdatedAt(updated == null ? null : updated.toLocalDateTime());
        return c;
    };

    private static final RowMapper<AgentMessage> MSG_MAPPER = (rs, rowNum) -> {
        AgentMessage m = new AgentMessage();
        m.setId(rs.getLong("id"));
        m.setConversationId(rs.getLong("conversation_id"));
        m.setRole(rs.getString("role"));
        m.setContent(rs.getString("content"));
        m.setToolName(rs.getString("tool_name"));
        m.setToolArgs(rs.getString("tool_args"));
        m.setToolResult(rs.getString("tool_result"));
        long providerId = rs.getLong("provider_id");
        m.setProviderId(rs.wasNull() ? null : providerId);
        m.setProviderName(rs.getString("provider_name"));
        m.setModel(rs.getString("model"));
        int latency = rs.getInt("latency_ms");
        m.setLatencyMs(rs.wasNull() ? null : latency);
        int prompt = rs.getInt("prompt_tokens");
        m.setPromptTokens(rs.wasNull() ? null : prompt);
        int completion = rs.getInt("completion_tokens");
        m.setCompletionTokens(rs.wasNull() ? null : completion);
        m.setStatus(rs.getString("status"));
        m.setLinksJson(rs.getString("links_json"));
        m.setRagSourcesJson(rs.getString("rag_sources_json"));
        int feedback = rs.getInt("feedback");
        m.setFeedback(rs.wasNull() ? null : feedback);
        Timestamp feedbackAt = rs.getTimestamp("feedback_at");
        m.setFeedbackAt(feedbackAt == null ? null : feedbackAt.toLocalDateTime());
        m.setFeedbackReason(rs.getString("feedback_reason"));
        long operatorId = rs.getLong("operator_id");
        m.setOperatorId(rs.wasNull() ? null : operatorId);
        m.setOperatorName(rs.getString("operator_name"));
        Timestamp created = rs.getTimestamp("created_at");
        m.setCreatedAt(created == null ? null : created.toLocalDateTime());
        return m;
    };

    private final JdbcTemplate jdbc;

    public AgentRepository(@Qualifier("agentJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long insertConversation(Conversation c) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO agent_conversation "
                    + "(conversation_no, buyer_id, guest_id, title, status, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, c.getConversationNo());
            if (c.getBuyerId() == null) {
                ps.setNull(2, Types.BIGINT);
            } else {
                ps.setLong(2, c.getBuyerId());
            }
            if (c.getGuestId() == null) {
                ps.setNull(3, Types.VARCHAR);
            } else {
                ps.setString(3, c.getGuestId());
            }
            ps.setString(4, c.getTitle());
            ps.setString(5, c.getStatus());
            ps.setTimestamp(6, Timestamp.valueOf(now));
            ps.setTimestamp(7, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0L : key.longValue();
    }

    public Optional<Conversation> findByNo(String conversationNo) {
        List<Conversation> list = jdbc.query("SELECT * FROM agent_conversation WHERE conversation_no = ?",
                CONV_MAPPER, conversationNo);
        return list.stream().findFirst();
    }

    public void updateTitle(long id, String title) {
        jdbc.update("UPDATE agent_conversation SET title = ?, updated_at = ? WHERE id = ?",
                title, Timestamp.valueOf(LocalDateTime.now()), id);
    }

    public void updateHandoff(long id) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE agent_conversation SET status = ?, handoff_requested_at = ?, human_agent_id = NULL, "
                        + "human_agent_name = NULL, human_started_at = NULL, human_ended_at = NULL, updated_at = ? WHERE id = ?",
                Conversation.STATUS_WAITING_HUMAN, Timestamp.valueOf(now), Timestamp.valueOf(now), id);
    }

    /** 买家恢复智能客服：状态回到 ACTIVE；若之前处于人工接待中则记录结束时间。 */
    public void updateResume(long id) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE agent_conversation SET status = ?, human_ended_at = IF(status = ?, ?, human_ended_at), updated_at = ? WHERE id = ?",
                Conversation.STATUS_ACTIVE, Conversation.STATUS_HUMAN_SERVING, Timestamp.valueOf(now), Timestamp.valueOf(now), id);
    }

    /** 平台人工坐席开始接待：待人工（或已由同一坐席接待）转为 HUMAN_SERVING。 */
    public void acceptHuman(long id, long operatorId, String operatorName) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE agent_conversation SET status = ?, human_agent_id = ?, human_agent_name = ?, "
                        + "human_started_at = COALESCE(human_started_at, ?), human_ended_at = NULL, updated_at = ? WHERE id = ?",
                Conversation.STATUS_HUMAN_SERVING, operatorId, operatorName, Timestamp.valueOf(now), Timestamp.valueOf(now), id);
    }

    /** 平台人工坐席结束接待：状态回到 ACTIVE，记录结束时间并保留最近坐席信息。 */
    public void endHuman(long id) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE agent_conversation SET status = ?, human_ended_at = ?, updated_at = ? WHERE id = ?",
                Conversation.STATUS_ACTIVE, Timestamp.valueOf(now), Timestamp.valueOf(now), id);
    }

    public void touch(long id) {
        jdbc.update("UPDATE agent_conversation SET updated_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now()), id);
    }

    /** 更新会话滚动摘要及已覆盖到的最大消息 ID。 */
    public void updateSummary(long conversationId, String summary, long untilMessageId) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE agent_conversation SET summary = ?, summary_until_message_id = ?, summary_updated_at = ?, updated_at = ? WHERE id = ?",
                summary, untilMessageId, Timestamp.valueOf(now), Timestamp.valueOf(now), conversationId);
    }

    public void updateLastProvider(long id, Long providerId, String providerName) {
        jdbc.update("UPDATE agent_conversation SET last_provider_id = ?, last_provider_name = ?, updated_at = ? WHERE id = ?",
                providerId, providerName, Timestamp.valueOf(LocalDateTime.now()), id);
    }

    public long insertMessage(AgentMessage m) {
        LocalDateTime now = m.getCreatedAt() == null ? LocalDateTime.now() : m.getCreatedAt();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO agent_message "
                    + "(conversation_id, role, content, tool_name, tool_args, tool_result, provider_id, provider_name, "
                    + "model, latency_ms, prompt_tokens, completion_tokens, status, links_json, rag_sources_json, "
                    + "operator_id, operator_name, created_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, m.getConversationId());
            ps.setString(2, m.getRole());
            ps.setString(3, m.getContent());
            ps.setString(4, m.getToolName());
            ps.setString(5, m.getToolArgs());
            ps.setString(6, m.getToolResult());
            if (m.getProviderId() == null) {
                ps.setNull(7, Types.BIGINT);
            } else {
                ps.setLong(7, m.getProviderId());
            }
            ps.setString(8, m.getProviderName());
            ps.setString(9, m.getModel());
            if (m.getLatencyMs() == null) {
                ps.setNull(10, Types.INTEGER);
            } else {
                ps.setInt(10, m.getLatencyMs());
            }
            if (m.getPromptTokens() == null) {
                ps.setNull(11, Types.INTEGER);
            } else {
                ps.setInt(11, m.getPromptTokens());
            }
            if (m.getCompletionTokens() == null) {
                ps.setNull(12, Types.INTEGER);
            } else {
                ps.setInt(12, m.getCompletionTokens());
            }
            ps.setString(13, m.getStatus() == null ? AgentMessage.STATUS_OK : m.getStatus());
            ps.setString(14, m.getLinksJson());
            ps.setString(15, m.getRagSourcesJson());
            if (m.getOperatorId() == null) {
                ps.setNull(16, Types.BIGINT);
            } else {
                ps.setLong(16, m.getOperatorId());
            }
            ps.setString(17, m.getOperatorName());
            ps.setTimestamp(18, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0L : key.longValue();
    }

    /**
     * 更新助手消息的用户反馈（仅允许 ASSISTANT 角色）；feedback 为 null 表示取消反馈，reason 仅点踩时有值。
     * 返回受影响行数，0 表示消息不存在或不属于该会话。
     */
    public int updateFeedback(long messageId, long conversationId, Integer feedback, String reason) {
        if (feedback == null) {
            return jdbc.update("UPDATE agent_message SET feedback = NULL, feedback_at = NULL, feedback_reason = NULL "
                    + "WHERE id = ? AND conversation_id = ? AND role = 'ASSISTANT'", messageId, conversationId);
        }
        return jdbc.update("UPDATE agent_message SET feedback = ?, feedback_at = ?, feedback_reason = ? "
                        + "WHERE id = ? AND conversation_id = ? AND role = 'ASSISTANT'",
                feedback, Timestamp.valueOf(LocalDateTime.now()), reason, messageId, conversationId);
    }

    public List<AgentMessage> listMessages(long conversationId, boolean includeTool) {
        String sql = includeTool
                ? "SELECT * FROM agent_message WHERE conversation_id = ? ORDER BY id ASC"
                : "SELECT * FROM agent_message WHERE conversation_id = ? AND role <> 'TOOL' ORDER BY id ASC";
        return jdbc.query(sql, MSG_MAPPER, conversationId);
    }

    /** 增量查询：返回某条消息之后产生的新消息（不含工具调用记录），用于买家轮询人工回复。 */
    public List<AgentMessage> listMessagesAfter(long conversationId, long afterId) {
        return jdbc.query("SELECT * FROM agent_message WHERE conversation_id = ? AND id > ? AND role <> 'TOOL' ORDER BY id ASC",
                MSG_MAPPER, conversationId, afterId);
    }

    /**
     * 买家 / 游客自己的历史会话列表（按最近更新时间倒序）：登录买家按 buyer_id 过滤，
     * 游客按 guest_id 过滤且只匹配游客会话（buyer_id IS NULL），互相不可见。
     */
    public List<AgentDtos.MemberConversationItem> listMemberConversations(Long buyerId, String guestId, int limit) {
        String sql;
        Object[] args;
        String base = "SELECT c.conversation_no, c.title, c.status, c.updated_at, "
                + "(SELECT COUNT(*) FROM agent_message m WHERE m.conversation_id = c.id AND m.role <> 'TOOL') AS message_count "
                + "FROM agent_conversation c ";
        if (buyerId != null) {
            sql = base + "WHERE c.buyer_id = ? ORDER BY c.updated_at DESC, c.id DESC LIMIT ?";
            args = new Object[]{buyerId, limit};
        } else {
            sql = base + "WHERE c.buyer_id IS NULL AND c.guest_id = ? ORDER BY c.updated_at DESC, c.id DESC LIMIT ?";
            args = new Object[]{guestId, limit};
        }
        return jdbc.query(sql, (rs, rowNum) -> {
            Timestamp updated = rs.getTimestamp("updated_at");
            return new AgentDtos.MemberConversationItem(
                    rs.getString("conversation_no"),
                    rs.getString("title"),
                    rs.getString("status"),
                    rs.getLong("message_count"),
                    updated == null ? null : updated.toLocalDateTime().format(FMT));
        }, args);
    }

    public List<ConversationListItem> listConversations(String status, String keyword, int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(status, keyword, args);
        args.add(limit);
        args.add(offset);
        String sql = "SELECT c.*, (SELECT COUNT(*) FROM agent_message m WHERE m.conversation_id = c.id AND m.role <> 'TOOL') AS message_count "
                + "FROM agent_conversation c " + where
                + " ORDER BY c.updated_at DESC, c.id DESC LIMIT ? OFFSET ?";
        return jdbc.query(sql, (rs, rowNum) -> {
            Conversation c = CONV_MAPPER.mapRow(rs, rowNum);
            long count = rs.getLong("message_count");
            return new ConversationListItem(c, count);
        }, args.toArray());
    }

    public long countConversations(String status, String keyword) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(status, keyword, args);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM agent_conversation c " + where, Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    private String buildWhere(String status, String keyword, List<Object> args) {
        StringBuilder where = new StringBuilder("WHERE 1 = 1");
        if (status != null && !status.isBlank()) {
            where.append(" AND c.status = ?");
            args.add(status.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + escapeLike(keyword.trim()) + "%";
            where.append(" AND (c.conversation_no LIKE ? OR c.title LIKE ? OR EXISTS ("
                    + "SELECT 1 FROM agent_message m2 WHERE m2.conversation_id = c.id AND m2.role = 'USER' AND m2.content LIKE ?))");
            args.add(like);
            args.add(like);
            args.add(like);
        }
        return where.toString();
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public record ConversationListItem(Conversation conversation, long messageCount) {
    }
}
