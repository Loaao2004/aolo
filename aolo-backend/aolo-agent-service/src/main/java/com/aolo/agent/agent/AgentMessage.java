package com.aolo.agent.agent;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 智能客服消息（agent_message）。
 */
@Data
public class AgentMessage {

    public static final String ROLE_USER = "USER";
    public static final String ROLE_ASSISTANT = "ASSISTANT";
    public static final String ROLE_SYSTEM = "SYSTEM";
    public static final String ROLE_TOOL = "TOOL";
    /** 人工坐席回复。 */
    public static final String ROLE_HUMAN = "HUMAN";

    public static final String STATUS_OK = "OK";
    public static final String STATUS_ERROR = "ERROR";

    private Long id;
    private Long conversationId;
    private String role;
    private String content;
    private String toolName;
    private String toolArgs;
    private String toolResult;
    private Long providerId;
    private String providerName;
    private String model;
    private Integer latencyMs;
    private Integer promptTokens;
    private Integer completionTokens;
    private String status;
    private String linksJson;
    private String ragSourcesJson;
    private Integer feedback;
    private LocalDateTime feedbackAt;
    private String feedbackReason;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createdAt;
}
