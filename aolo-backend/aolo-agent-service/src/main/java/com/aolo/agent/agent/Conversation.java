package com.aolo.agent.agent;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 智能客服会话（agent_conversation）。
 */
@Data
public class Conversation {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_WAITING_HUMAN = "WAITING_HUMAN";

    private Long id;
    private String conversationNo;
    private Long buyerId;
    private String guestId;
    private String title;
    private String status;
    private Long lastProviderId;
    private String lastProviderName;
    private LocalDateTime handoffRequestedAt;
    private String summary;
    private Long summaryUntilMessageId;
    private LocalDateTime summaryUpdatedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
