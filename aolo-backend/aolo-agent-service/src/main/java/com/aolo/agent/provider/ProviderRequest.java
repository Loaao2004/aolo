package com.aolo.agent.provider;

import lombok.Data;

/**
 * 新增/编辑模型厂商请求体；apiKey 在编辑时留空表示不修改。
 */
@Data
public class ProviderRequest {

    private String name;
    private String baseUrl;
    private String model;
    private String apiKey;
    private Integer weight;
    private Integer timeoutMs;
    private Boolean enabled;
    private Integer sortOrder;
}
