package com.aolo.agent;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.agent.config.AgentProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 电商智能 Agent 客服服务（独立部署，端口 8087）。
 * 职责：多厂商模型接入与负载分流、Agent 工具调用循环、买家/游客对话与 SSE 流式输出、
 * 转人工标记、平台端模型接入与会话监管。
 */
@SpringBootApplication
@EnableConfigurationProperties({AgentProperties.class})
public class AoloAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(AoloAgentApplication.class, args);
    }

    @Bean
    @Primary
    public StpLogic memberStpLogic() {
        return new StpLogic("member");
    }

    @Bean
    public StpLogic merchantStpLogic() {
        return new StpLogic("merchant");
    }

    @Bean
    public StpLogic platformStpLogic() {
        return new StpLogic("platform");
    }
}
