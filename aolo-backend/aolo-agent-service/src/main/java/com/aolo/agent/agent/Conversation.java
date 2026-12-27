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
    /** 人工坐席已接入，正在人工接待。 */
    public static final String STATUS_HUMAN_SERVING = "HUMAN_SERVING";

    private Long id;
    private String conversationNo;
    private Long buyerId;
    private String guestId;
    private String title;
    private String status;
    private Long lastProviderId;
    private String lastProviderName;
    private LocalDateTime handoffRequestedAt;
    private Long humanAgentId;
    private String humanAgentName;
    private LocalDateTime humanStartedAt;
    private LocalDateTime humanEndedAt;
    private String summary;
    private Long summaryUntilMessageId;
    private LocalDateTime summaryUpdatedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
