-- 智能客服增强：RAG 知识库（文档 + 分块）与助手消息的知识库来源列
-- 幂等：可重复执行；知识库内容由 agent-service 启动时从 classpath:kb/*.md 分块入库，不在 SQL 里硬编码。
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `aolo_agent`.`agent_kb_document` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT,
    `source_key`    VARCHAR(64)  NOT NULL COMMENT '知识库源文件名（不含扩展名），用于幂等更新',
    `title`         VARCHAR(128) NOT NULL COMMENT '文档标题',
    `category`      VARCHAR(32)  NOT NULL COMMENT '分类：售后/发货/优惠券/活动/通用等',
    `content_hash`  VARCHAR(64)  NOT NULL COMMENT '原文 SHA-256，内容未变则跳过重新分块',
    `chunk_count`   INT          NOT NULL DEFAULT 0 COMMENT '分块数量',
    `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_kb_source` (`source_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='智能客服 RAG 知识库文档';

CREATE TABLE IF NOT EXISTS `aolo_agent`.`agent_kb_chunk` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT,
    `document_id`   BIGINT       NOT NULL COMMENT '所属文档',
    `chunk_index`   INT          NOT NULL COMMENT '分块序号（从 0 开始）',
    `title`         VARCHAR(128) NOT NULL COMMENT '文档标题冗余，便于检索结果展示',
    `content`       TEXT         NOT NULL COMMENT '分块文本',
    `char_count`    INT          NOT NULL DEFAULT 0,
    `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_agent_kb_chunk_doc` (`document_id`, `chunk_index`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='智能客服 RAG 知识库分块';

-- 兼容已存在的数据卷：agent_message 追加 RAG 来源列（新库已在 v7_agent.sql 中定义）
SET @rag_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_message'
      AND COLUMN_NAME = 'rag_sources_json'
);
SET @add_rag_col := IF(@rag_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_message` ADD COLUMN `rag_sources_json` TEXT NULL COMMENT ''RAG 命中的知识库来源 JSON'' AFTER `links_json`',
    'SELECT 1');
PREPARE stmt FROM @add_rag_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
