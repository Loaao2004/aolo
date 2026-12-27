package com.aolo.agent.kb;

import com.aolo.agent.config.AgentProperties;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * RAG 知识库：启动时把 classpath:kb/*.md 按段落切块入库（内容哈希不变则跳过），
 * 对话时用 BM25 检索 Top-K 片段，注入系统提示词并回传来源标题。
 */
@Slf4j
@Service
public class KnowledgeBaseService {

    private static final int CHUNK_MAX_CHARS = 160;

    private final JdbcTemplate jdbc;
    private final AgentProperties properties;

    public KnowledgeBaseService(@Qualifier("agentJdbcTemplate") JdbcTemplate jdbc, AgentProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @PostConstruct
    public void ingestOnStartup() {
        try {
            int changed = ingest();
            log.info("知识库初始化完成，更新文档 {} 篇", changed);
        } catch (Exception e) {
            log.warn("知识库初始化失败（请确认已执行 db/v8_agent_rag_mcp.sql）: {}", e.getMessage());
        }
    }

    /**
     * 扫描并入库知识库文档：按内容哈希幂等更新，每次更新会重新切块。
     */
    public synchronized int ingest() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath*:kb/*.md");
        Arrays.sort(resources, Comparator.comparing(r -> String.valueOf(r.getFilename())));
        int updated = 0;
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
            String title = sourceKey;
            String body = raw;
            if (raw.startsWith("# ")) {
                int lineEnd = raw.indexOf('\n');
                title = lineEnd > 0 ? raw.substring(2, lineEnd).trim() : raw.substring(2).trim();
                body = lineEnd > 0 ? raw.substring(lineEnd + 1).trim() : "";
            }
            String category = categoryOf(sourceKey);
            // 哈希包含切块参数：内容或切块策略变化时都会触发重新分块入库
            String hash = sha256(raw + "\n#chunk=" + CHUNK_MAX_CHARS);
            List<Map<String, Object>> existing = jdbc.queryForList(
                    "SELECT id, content_hash FROM agent_kb_document WHERE source_key = ?", sourceKey);
            if (!existing.isEmpty() && hash.equals(String.valueOf(existing.get(0).get("content_hash")))) {
                continue;
            }
            List<String> chunks = splitChunks(body);
            LocalDateTime now = LocalDateTime.now();
            if (existing.isEmpty()) {
                long docId = insertDocument(sourceKey, title, category, hash, chunks.size(), now);
                insertChunks(docId, title, chunks, now);
            } else {
                long docId = ((Number) existing.get(0).get("id")).longValue();
                jdbc.update("DELETE FROM agent_kb_chunk WHERE document_id = ?", docId);
                jdbc.update("UPDATE agent_kb_document SET title = ?, category = ?, content_hash = ?, chunk_count = ?, updated_at = ? WHERE id = ?",
                        title, category, hash, chunks.size(), Timestamp.valueOf(now), docId);
                insertChunks(docId, title, chunks, now);
            }
            updated++;
        }
        return updated;
    }

    /**
     * 检索知识库：查询词未命中领域词或分数低于阈值返回空列表。
     */
    public List<RagHit> retrieve(String query) {
        if (!properties.isRagEnabled() || query == null || query.isBlank()) {
            return List.of();
        }
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT title, content FROM agent_kb_chunk ORDER BY id ASC");
            if (rows.isEmpty()) {
                return List.of();
            }
            List<Bm25Retriever.Doc> docs = new ArrayList<>(rows.size());
            for (Map<String, Object> row : rows) {
                docs.add(new Bm25Retriever.Doc(String.valueOf(row.get("title")), String.valueOf(row.get("content"))));
            }
            List<Bm25Retriever.Hit> hits = Bm25Retriever.rank(query, docs, properties.getRagTopK(), properties.getRagMinScore());
            List<RagHit> results = new ArrayList<>(hits.size());
            for (Bm25Retriever.Hit hit : hits) {
                Bm25Retriever.Doc doc = docs.get(hit.index());
                results.add(new RagHit(doc.title(), doc.content(), hit.score()));
            }
            return results;
        } catch (Exception e) {
            log.warn("知识库检索失败: {}", e.getMessage());
            return List.of();
        }
    }

    public int chunkCount() {
        try {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM agent_kb_chunk", Integer.class);
            return count == null ? 0 : count;
        } catch (Exception e) {
            return 0;
        }
    }

    public int documentCount() {
        try {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM agent_kb_document", Integer.class);
            return count == null ? 0 : count;
        } catch (Exception e) {
            return 0;
        }
    }

    /** 平台端知识库文档列表（按分类、序号排序）。 */
    public List<Map<String, Object>> listDocuments() {
        try {
            return jdbc.queryForList("SELECT id, source_key, title, category, chunk_count, updated_at FROM agent_kb_document ORDER BY id ASC");
        } catch (Exception e) {
            log.warn("查询知识库文档失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 平台端查看某篇文档的全部分块。 */
    public List<Map<String, Object>> listChunks(long documentId) {
        try {
            return jdbc.queryForList("SELECT id, document_id, chunk_index, title, content, char_count FROM agent_kb_chunk WHERE document_id = ? ORDER BY chunk_index ASC", documentId);
        } catch (Exception e) {
            log.warn("查询知识库分块失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 平台端检索测试：返回抽取的领域词与命中片段（与实际对话检索口径一致）。 */
    public List<String> extractTerms(String query) {
        return Bm25Retriever.extractQueryTerms(query);
    }

    // ==================== 切块与入库 ====================

    static List<String> splitChunks(String body) {
        List<String> chunks = new ArrayList<>();
        String[] paragraphs = body.split("\\n\\s*\\n");
        StringBuilder current = new StringBuilder();
        for (String raw : paragraphs) {
            String paragraph = raw.trim();
            if (paragraph.isEmpty()) {
                continue;
            }
            if (paragraph.length() > CHUNK_MAX_CHARS) {
                flushChunk(current, chunks);
                chunks.addAll(splitLongParagraph(paragraph));
                continue;
            }
            if (current.length() > 0 && current.length() + paragraph.length() + 1 > CHUNK_MAX_CHARS) {
                flushChunk(current, chunks);
            }
            if (current.length() > 0) {
                current.append('\n');
            }
            current.append(paragraph);
        }
        flushChunk(current, chunks);
        if (chunks.isEmpty() && !body.isBlank()) {
            chunks.add(body.trim());
        }
        return chunks;
    }

    private static List<String> splitLongParagraph(String paragraph) {
        List<String> pieces = new ArrayList<>();
        String[] sentences = paragraph.split("(?<=[。！？；\\n])");
        StringBuilder current = new StringBuilder();
        for (String raw : sentences) {
            String sentence = raw.trim();
            if (sentence.isEmpty()) {
                continue;
            }
            if (sentence.length() > CHUNK_MAX_CHARS) {
                flushChunk(current, pieces);
                for (int i = 0; i < sentence.length(); i += CHUNK_MAX_CHARS) {
                    pieces.add(sentence.substring(i, Math.min(sentence.length(), i + CHUNK_MAX_CHARS)));
                }
                continue;
            }
            if (current.length() > 0 && current.length() + sentence.length() > CHUNK_MAX_CHARS) {
                flushChunk(current, pieces);
            }
            current.append(sentence);
        }
        flushChunk(current, pieces);
        return pieces;
    }

    private static void flushChunk(StringBuilder current, List<String> target) {
        if (current.length() > 0) {
            target.add(current.toString().trim());
            current.setLength(0);
        }
    }

    private long insertDocument(String sourceKey, String title, String category, String hash, int chunkCount, LocalDateTime now) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO agent_kb_document (source_key, title, category, content_hash, chunk_count, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, sourceKey);
            ps.setString(2, title);
            ps.setString(3, category);
            ps.setString(4, hash);
            ps.setInt(5, chunkCount);
            ps.setTimestamp(6, Timestamp.valueOf(now));
            ps.setTimestamp(7, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0L : key.longValue();
    }

    private void insertChunks(long docId, String title, List<String> chunks, LocalDateTime now) {
        for (int i = 0; i < chunks.size(); i++) {
            String content = chunks.get(i);
            jdbc.update("INSERT INTO agent_kb_chunk (document_id, chunk_index, title, content, char_count, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    docId, i, title, content, content.length(), Timestamp.valueOf(now));
        }
    }

    private static String categoryOf(String sourceKey) {
        if (sourceKey.startsWith("after-sale") || sourceKey.startsWith("refund")) return "售后";
        if (sourceKey.startsWith("shipping") || sourceKey.startsWith("delivery")) return "发货";
        if (sourceKey.startsWith("coupon")) return "优惠券";
        if (sourceKey.startsWith("seckill") || sourceKey.startsWith("promotion")) return "活动";
        if (sourceKey.startsWith("order")) return "订单";
        if (sourceKey.startsWith("payment")) return "支付";
        if (sourceKey.startsWith("invoice")) return "发票";
        if (sourceKey.startsWith("human")) return "人工客服";
        if (sourceKey.startsWith("account")) return "账号安全";
        if (sourceKey.startsWith("privacy")) return "隐私保护";
        if (sourceKey.startsWith("platform") || sourceKey.startsWith("consumer")) return "平台治理";
        if (sourceKey.startsWith("review")) return "评价";
        if (sourceKey.startsWith("cart")) return "购物";
        if (sourceKey.startsWith("ai-assistant")) return "使用指南";
        return "常见问题";
    }

    private static String sha256(String text) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
