package com.aolo.agent.kb;

import com.aolo.agent.config.AgentProperties;
import com.aolo.agent.web.BizException;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * RAG 知识库：启动/重建索引时把 classpath:kb/*.md 按段落切块入库（内容哈希不变则跳过），
 * 支持平台端在线新增/编辑/恢复默认与记录未命中提问；对话时用 BM25 检索 Top-K 片段，注入系统提示词并回传来源标题。
 */
@Slf4j
@Service
public class KnowledgeBaseService {

    private static final int CHUNK_MAX_CHARS = 160;
    public static final String SOURCE_BUILTIN = "BUILTIN";
    public static final String SOURCE_CUSTOM = "CUSTOM";

    private final JdbcTemplate jdbc;
    private final AgentProperties properties;

    public KnowledgeBaseService(@Qualifier("agentJdbcTemplate") JdbcTemplate jdbc, AgentProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public record IngestSummary(int updatedDocuments, int removedDocuments, int skippedManual,
                                int totalDocuments, int totalChunks) {
    }

    record ParsedDoc(String title, String body) {
    }

    @PostConstruct
    public void ingestOnStartup() {
        try {
            IngestSummary summary = ingest();
            log.info("知识库初始化完成：更新文档 {} 篇，移除 {} 篇，跳过人工编辑 {} 篇，当前共 {} 篇 / {} 个分块",
                    summary.updatedDocuments(), summary.removedDocuments(), summary.skippedManual(),
                    summary.totalDocuments(), summary.totalChunks());
        } catch (Exception e) {
            log.warn("知识库初始化失败（请确认已执行 db/v8_agent_rag_mcp.sql、db/v10_agent_improvements.sql）: {}", e.getMessage());
        }
    }

    /**
     * 扫描并入库 classpath:kb/*.md 内置文档：按内容哈希幂等更新，内容变化时重新切块；
     * 平台端人工编辑过的内置文档（manual_edited=1）跳过不覆盖；classpath 中已不存在的内置文档会被移除。
     */
    public synchronized IngestSummary ingest() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath*:kb/*.md");
        Arrays.sort(resources, Comparator.comparing(r -> String.valueOf(r.getFilename())));
        int updated = 0;
        int skippedManual = 0;
        Set<String> scannedKeys = new HashSet<>();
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
            scannedKeys.add(sourceKey);
            ParsedDoc parsed = parseMarkdown(raw);
            String title = parsed.title().isEmpty() ? sourceKey : parsed.title();
            String category = categoryOf(sourceKey);
            // 哈希包含切块参数：内容或切块策略变化时都会触发重新分块入库
            String hash = contentHash(raw);
            Map<String, Object> existing = findDocBySourceKey(sourceKey);
            LocalDateTime now = LocalDateTime.now();
            if (existing == null) {
                List<String> chunks = splitChunks(parsed.body());
                long docId = insertDocument(sourceKey, title, category, SOURCE_BUILTIN, false, raw, hash, chunks.size(), now);
                insertChunks(docId, title, chunks, now);
                updated++;
                continue;
            }
            long docId = ((Number) existing.get("id")).longValue();
            if (toFlag(existing.get("manual_edited"))) {
                skippedManual++;
                continue;
            }
            if (hash.equals(String.valueOf(existing.get("content_hash")))) {
                if (existing.get("raw_content") == null) {
                    jdbc.update("UPDATE agent_kb_document SET raw_content = ? WHERE id = ?", raw, docId);
                }
                continue;
            }
            replaceChunks(docId, title, category, SOURCE_BUILTIN, false, raw, hash, parsed.body(), now);
            updated++;
        }
        int removed = 0;
        List<Map<String, Object>> builtins = jdbc.queryForList(
                "SELECT id, source_key FROM agent_kb_document WHERE source_type = ? AND manual_edited = 0", SOURCE_BUILTIN);
        for (Map<String, Object> row : builtins) {
            if (scannedKeys.contains(String.valueOf(row.get("source_key")))) {
                continue;
            }
            long docId = ((Number) row.get("id")).longValue();
            jdbc.update("DELETE FROM agent_kb_chunk WHERE document_id = ?", docId);
            jdbc.update("DELETE FROM agent_kb_document WHERE id = ?", docId);
            removed++;
        }
        return new IngestSummary(updated, removed, skippedManual, documentCount(), chunkCount());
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

    /**
     * 记录规则类提问未命中：仅当问题包含领域词但检索无结果时记录（普通闲聊、商品推荐类问题不计入）。
     */
    public void recordMiss(String query) {
        if (!properties.isRagEnabled() || query == null || query.isBlank()) {
            return;
        }
        try {
            List<String> terms = Bm25Retriever.extractQueryTerms(query);
            if (terms.isEmpty()) {
                return;
            }
            String normalized = query.replaceAll("\\s+", " ").trim();
            if (normalized.length() > 200) {
                normalized = normalized.substring(0, 200);
            }
            jdbc.update("INSERT INTO agent_rag_miss (query, terms, created_at) VALUES (?, ?, ?)",
                    normalized, String.join(",", terms), Timestamp.valueOf(LocalDateTime.now()));
        } catch (Exception e) {
            log.warn("记录 RAG 未命中失败: {}", e.getMessage());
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
            return jdbc.queryForList("SELECT id, source_key, title, category, source_type, manual_edited, chunk_count, updated_at "
                    + "FROM agent_kb_document ORDER BY id ASC");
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

    /** 平台端查看文档详情（含正文内容，去掉 `# 标题` 行）。 */
    public Map<String, Object> documentDetail(long documentId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, source_key, title, category, source_type, manual_edited, chunk_count, raw_content, updated_at "
                        + "FROM agent_kb_document WHERE id = ?", documentId);
        if (rows.isEmpty()) {
            throw new BizException(404, "知识库文档不存在");
        }
        Map<String, Object> row = new HashMap<>(rows.get(0));
        String raw = row.get("raw_content") == null ? "" : String.valueOf(row.get("raw_content"));
        row.put("content", parseMarkdown(raw).body());
        return row;
    }

    /** 平台端新增自定义文档：标题、分类、正文（Markdown 纯文本），立即切块生效。 */
    public synchronized long createCustomDocument(String title, String category, String content) {
        String t = validateTitle(title);
        String c = validateCategory(category);
        String body = validateContent(content);
        String raw = buildRaw(t, body);
        String sourceKey = "custom-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String hash = contentHash(raw);
        List<String> chunks = splitChunks(body);
        LocalDateTime now = LocalDateTime.now();
        long docId = insertDocument(sourceKey, t, c, SOURCE_CUSTOM, false, raw, hash, chunks.size(), now);
        insertChunks(docId, t, chunks, now);
        return docId;
    }

    /**
     * 平台端编辑文档并立即重新切块生效：
     * 内置文档被编辑后标记 manual_edited=1（重启/重建索引不会覆盖），自定义文档直接更新。
     */
    public synchronized void updateDocument(long documentId, String title, String category, String content) {
        String t = validateTitle(title);
        String c = validateCategory(category);
        String body = validateContent(content);
        Map<String, Object> doc = requireDocument(documentId);
        boolean builtin = SOURCE_BUILTIN.equals(String.valueOf(doc.get("source_type")));
        String raw = buildRaw(t, body);
        replaceChunks(documentId, t, c, builtin ? SOURCE_BUILTIN : SOURCE_CUSTOM, builtin, raw, contentHash(raw), body, LocalDateTime.now());
    }

    /** 内置文档恢复默认：清除人工编辑标记并按 classpath 原文重新入库。 */
    public synchronized void resetBuiltinDocument(long documentId) throws Exception {
        Map<String, Object> doc = requireDocument(documentId);
        if (!SOURCE_BUILTIN.equals(String.valueOf(doc.get("source_type")))) {
            throw new BizException(400, "仅内置文档支持恢复默认");
        }
        jdbc.update("UPDATE agent_kb_document SET manual_edited = 0 WHERE id = ?", documentId);
        ingest();
    }

    /** 删除自定义文档（内置文档不可删除）。 */
    public synchronized void deleteCustomDocument(long documentId) {
        Map<String, Object> doc = requireDocument(documentId);
        if (SOURCE_BUILTIN.equals(String.valueOf(doc.get("source_type")))) {
            throw new BizException(400, "内置文档不可删除，可对其编辑或恢复默认");
        }
        jdbc.update("DELETE FROM agent_kb_chunk WHERE document_id = ?", documentId);
        jdbc.update("DELETE FROM agent_kb_document WHERE id = ?", documentId);
    }

    /** 平台端检索测试：返回抽取的领域词与命中片段（与实际对话检索口径一致）。 */
    public List<String> extractTerms(String query) {
        return Bm25Retriever.extractQueryTerms(query);
    }

    // ==================== 解析、校验与入库辅助 ====================

    static ParsedDoc parseMarkdown(String raw) {
        String value = raw == null ? "" : raw.replace("\r\n", "\n").trim();
        if (value.startsWith("# ")) {
            int lineEnd = value.indexOf('\n');
            String title = lineEnd > 0 ? value.substring(2, lineEnd).trim() : value.substring(2).trim();
            String body = lineEnd > 0 ? value.substring(lineEnd + 1).trim() : "";
            return new ParsedDoc(title, body);
        }
        return new ParsedDoc("", value);
    }

    private static String buildRaw(String title, String body) {
        return "# " + title + "\n\n" + body;
    }

    private static String validateTitle(String title) {
        String value = title == null ? "" : title.trim();
        if (value.isEmpty() || value.length() > 60) {
            throw new BizException(400, "标题需为 1～60 个字符");
        }
        return value;
    }

    private static String validateCategory(String category) {
        String value = category == null ? "" : category.trim();
        if (value.isEmpty() || value.length() > 20) {
            throw new BizException(400, "分类需为 1～20 个字符");
        }
        return value;
    }

    private static String validateContent(String content) {
        String value = content == null ? "" : content.replace("\r\n", "\n").trim();
        if (value.length() < 5) {
            throw new BizException(400, "正文至少 5 个字符");
        }
        if (value.length() > 20000) {
            throw new BizException(400, "正文最多 20000 个字符");
        }
        return value;
    }

    private Map<String, Object> requireDocument(long documentId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, source_key, source_type, manual_edited FROM agent_kb_document WHERE id = ?", documentId);
        if (rows.isEmpty()) {
            throw new BizException(404, "知识库文档不存在");
        }
        return rows.get(0);
    }

    private Map<String, Object> findDocBySourceKey(String sourceKey) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, content_hash, source_type, manual_edited, raw_content FROM agent_kb_document WHERE source_key = ?", sourceKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void replaceChunks(long docId, String title, String category, String sourceType, boolean manualEdited,
                               String raw, String hash, String body, LocalDateTime now) {
        List<String> chunks = splitChunks(body);
        jdbc.update("DELETE FROM agent_kb_chunk WHERE document_id = ?", docId);
        jdbc.update("UPDATE agent_kb_document SET title = ?, category = ?, source_type = ?, manual_edited = ?, raw_content = ?, "
                        + "content_hash = ?, chunk_count = ?, updated_at = ? WHERE id = ?",
                title, category, sourceType, manualEdited ? 1 : 0, raw, hash, chunks.size(), Timestamp.valueOf(now), docId);
        insertChunks(docId, title, chunks, now);
    }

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

    private long insertDocument(String sourceKey, String title, String category, String sourceType, boolean manualEdited,
                                String raw, String hash, int chunkCount, LocalDateTime now) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO agent_kb_document (source_key, title, category, source_type, manual_edited, raw_content, "
                            + "content_hash, chunk_count, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, sourceKey);
            ps.setString(2, title);
            ps.setString(3, category);
            ps.setString(4, sourceType);
            ps.setInt(5, manualEdited ? 1 : 0);
            ps.setString(6, raw);
            ps.setString(7, hash);
            ps.setInt(8, chunkCount);
            ps.setTimestamp(9, Timestamp.valueOf(now));
            ps.setTimestamp(10, Timestamp.valueOf(now));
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

    private static String contentHash(String raw) {
        try {
            return sha256(raw + "\n#chunk=" + CHUNK_MAX_CHARS);
        } catch (Exception e) {
            throw new IllegalStateException("计算知识库内容哈希失败", e);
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
