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

    /** 每次请求模型时携带的历史消息条数。 */
    private int historyLimit = 10;

    /** 单条用户消息最大长度。 */
    private int maxContentLength = 2000;

    /** 单次回答整体最长流式时间（秒）。 */
    private int maxStreamSeconds = 90;
}
