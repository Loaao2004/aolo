package com.aolo.agent.agent;

import java.util.List;

/**
 * 智能客服对外视图对象（买家端 / 平台端）。
 */
public final class AgentDtos {

    private AgentDtos() {
    }

    public record ConversationView(String conversationNo, String title, String status) {
    }

    public record MemberMessage(Long id, String role, String content, String createdAt,
                                List<ActionLinkView> links, List<RagSourceView> sources, Integer feedback,
                                String feedbackReason) {
    }

    public record ActionLinkView(String label, String url) {
    }

    public record RagSourceView(String title, double score) {
    }

    public record MemberHistory(ConversationView conversation, List<MemberMessage> messages) {
    }

    public record MemberConversationItem(String conversationNo, String title, String status,
                                         long messageCount, String updatedAt) {
    }

    public record FeedbackView(long messageId, Integer feedback, String feedbackReason) {
    }

    public record PlatformConversationItem(String conversationNo, String userType, Long buyerId, String guestId,
                                           String title, String status, String handoffRequestedAt,
                                           long messageCount, String lastProviderName, String updatedAt) {
    }

    public record PlatformMessage(Long id, String role, String content, String toolName, String toolArgs,
                                  String toolResult, String providerName, String model, Integer latencyMs,
                                  String status, String createdAt, List<ActionLinkView> links,
                                  List<RagSourceView> sources, Integer feedback, String feedbackReason) {
    }

    public record PlatformConversationDetail(PlatformConversationItem conversation, List<PlatformMessage> messages,
                                             String summary) {
    }
}
