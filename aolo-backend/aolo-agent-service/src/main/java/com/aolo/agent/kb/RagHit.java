package com.aolo.agent.kb;

/**
 * RAG 检索命中的知识片段。
 */
public record RagHit(String title, String content, double score) {
}
