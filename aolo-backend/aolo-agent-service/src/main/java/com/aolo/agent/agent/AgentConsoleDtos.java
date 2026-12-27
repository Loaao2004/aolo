package com.aolo.agent.agent;

import com.aolo.agent.provider.ProviderView;

import java.util.List;

/**
 * 平台端智能客服控制台视图对象：运行总览与知识库。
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
            List<AgentDtos.PlatformConversationItem> recentConversations
    ) {
    }

    public record WaitingItem(String conversationNo, String userType, Long buyerId, String guestId,
                              String title, String handoffRequestedAt, String updatedAt) {
    }

    public record ToolStat(String toolName, long count) {
    }

    public record RagStat(String title, long count) {
    }

    public record KbDocumentView(long id, String sourceKey, String title, String category,
                                 int chunkCount, String updatedAt) {
    }

    public record KbDocumentList(List<KbDocumentView> documents, int totalDocuments, int totalChunks) {
    }

    public record KbChunkView(long id, long documentId, int chunkIndex, String title, String content, int charCount) {
    }

    public record KbSearchHit(String title, double score, String content) {
    }

    public record KbSearchResult(String query, List<String> terms, int topK, double minScore,
                                 List<KbSearchHit> hits) {
    }
}
