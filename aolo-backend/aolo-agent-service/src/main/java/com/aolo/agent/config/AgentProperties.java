package com.aolo.agent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 智能客服运行参数（前缀 app.agent）。
 */
@Data
@ConfigurationProperties(prefix = "app.agent")
public class AgentProperties {

    /** API Key 加密密钥（经 SHA-256 派生 AES-256 密钥）。 */
    private String secret = "aolo-dev-agent-secret-change-me";

    /** 每个身份每分钟最多发送的消息条数。 */
    private int rateLimitPerMinute = 20;

    /** Agent 单次回答最多执行的工具调用轮数。 */
    private int maxToolRounds = 4;

    /** 每次请求模型时携带的历史消息条数上限。 */
    private int historyLimit = 20;

    /** 每次请求模型时携带的历史消息估算 token 预算（超出时从最早的消息开始丢弃）。 */
    private int historyTokenBudget = 2400;

    /** 是否在上下文超出预算时把更早的对话压缩成摘要并注入上下文（模型失败时退回提取式摘要）。 */
    private boolean summaryEnabled = true;

    /** 单条用户消息最大长度。 */
    private int maxContentLength = 2000;

    /** 单次回答整体最长流式时间（秒）。 */
    private int maxStreamSeconds = 90;

    /** 是否通过 MCP 协议发现与调用工具（失败时自动回退本地直连 ToolExecutor）。 */
    private boolean mcpEnabled = true;

    /** MCP Server 端点（agent-service 自身暴露的 /api/agent/mcp）。 */
    private String mcpUrl = "http://127.0.0.1:8087/api/agent/mcp";

    /** 是否启用 RAG 知识库检索增强。 */
    private boolean ragEnabled = true;

    /** RAG 返回的最大知识片段数。 */
    private int ragTopK = 3;

    /** RAG 片段召回的最低 BM25 分数阈值，低于该值不注入提示词。 */
    private double ragMinScore = 0.9;

    /** 厂商连续失败达到该次数后触发熔断（进入冷却期，期间路由不再选择该厂商）。 */
    private int providerFailureThreshold = 3;

    /** 厂商熔断冷却时间（秒）。 */
    private int providerCooldownSeconds = 30;

    /** MCP 端点每个身份（游客标识 / 登录凭证 / IP）每分钟最多请求次数。 */
    private int mcpRateLimitPerMinute = 60;
}
