package com.aolo.agent.provider;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模型厂商接入配置（agent_provider）。
 */
@Data
public class Provider {

    private Long id;
    private String name;
    private String baseUrl;
    private String model;
    private String apiKeyCipher;
    private String apiKeyLast4;
    private int weight;
    private int timeoutMs;
    private boolean enabled;
    private int sortOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
