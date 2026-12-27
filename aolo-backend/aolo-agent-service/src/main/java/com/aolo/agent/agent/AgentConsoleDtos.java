package com.aolo.agent.agent;

import com.aolo.agent.provider.ProviderView;

import java.util.List;

/**
 * 平台端智能客服控制台视图对象：运行总览、知识库与 RAG 评测。
 */
public final class AgentConsoleDtos {

    private AgentConsoleDtos() {
    }

    public record Overview(
            int providerCount,
            int enabledProviderCount,
            List<ProviderView> providers,
            long conversationTotal,
            long conversationsToday,
            long messageTotal,
            long messagesToday,
            long waitingCount,
            List<WaitingItem> waitingConversations,
            long assistantCount,
            Long avgLatencyMs,
            long promptTokens,
            long completionTokens,
            long toolCallCount,
            List<ToolStat> toolStats,
            long ragReplyCount,
            List<RagStat> ragSourceStats,
            int kbDocumentCount,
            int kbChunkCount,
            boolean mcpEnabled,
            boolean ragEnabled,
            int toolCount,
            int ragTopK,
            double ragMinScore,
            List<AgentDtos.PlatformConversationItem> recentConversations,
            // 用户反馈闭环
            long feedbackUp,
            long feedbackDown,
            Double feedbackRate,
            List<NegativeFeedbackItem> negativeFeedbacks,
            // RAG 未命中提问
            long ragMissCount,
            List<RagMissStat> ragMissTop,
            // 厂商健康度与熔断
            List<ProviderHealthView> providerHealth,
            int providerFailureThreshold,
            int providerCooldownSeconds,
            // 点踩原因分布
            List<FeedbackReasonStat> feedbackReasonStats,
            // 人工坐席：人工接待中的会话数
            long servingCount
    ) {
    }

    public record WaitingItem(String conversationNo, String userType, Long buyerId, String guestId,
                              String title, String handoffRequestedAt, String updatedAt,
                              String status, String humanAgentName) {
    }

    public record ToolStat(String toolName, long count) {
    }

    public record RagStat(String title, long count) {
    }

    public record RagMissStat(String query, long count, String lastAt) {
    }

    public record NegativeFeedbackItem(long messageId, String conversationNo, String conversationTitle,
                                       String question, String answer, String providerName, String createdAt,
                                       String feedbackReason, String feedbackReasonLabel) {
    }

    public record FeedbackReasonStat(String reason, String label, long count) {
    }

    public record TrendPoint(String date, String label, long conversations, long messages,
                             long assistantReplies, long toolCalls, long tokens) {
    }

    public record Trend(int days, List<TrendPoint> points) {
    }

    public record ProviderHealthView(long providerId, String name, String model, boolean enabled, int weight,
                                     long successCount, long failureCount, long avgLatencyMs, int consecutiveFailures,
                                     boolean breakerOpen, long cooldownRemainingMs, String lastError, String lastErrorAt) {
    }

    public record KbDocumentView(long id, String sourceKey, String title, String category, String sourceType,
                                 boolean manualEdited, int chunkCount, String updatedAt) {
    }

    public record KbDocumentList(List<KbDocumentView> documents, int totalDocuments, int totalChunks) {
    }

    public record KbChunkView(long id, long documentId, int chunkIndex, String title, String content, int charCount) {
    }

    public record KbDocumentDetail(long id, String sourceKey, String title, String category, String sourceType,
                                   boolean manualEdited, int chunkCount, String updatedAt, String content) {
    }

    public record KbReindexResult(int updatedDocuments, int removedDocuments, int skippedManual,
                                  int totalDocuments, int totalChunks, String reindexedAt) {
    }

    public record KbSearchHit(String title, double score, String content) {
    }

    public record KbSearchResult(String query, List<String> terms, int topK, double minScore,
                                 List<KbSearchHit> hits) {
    }

    public record KbEvalHit(String sourceKey, String title, double score) {
    }

    public record KbEvalItem(String query, String expected, String expectedTitle, boolean negative, boolean passed,
                             List<String> terms, List<KbEvalHit> hits) {
    }

    public record KbEvalResult(int cases, int positiveCases, int negativeCases, int positiveHits,
                               double recallAt3, double mrrAt3, int negativeFalsePositives,
                               int topK, double minScore, String evaluatedAt, List<KbEvalItem> items) {
    }
}
