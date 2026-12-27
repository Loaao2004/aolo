package com.aolo.agent.agent;

import com.aolo.agent.config.AgentProperties;
import com.aolo.agent.mcp.McpClient;
import com.aolo.agent.tools.ToolExecution;
import com.aolo.agent.tools.ToolExecutor;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 工具调用网关：默认通过 MCP 协议发现并调用工具（tools/list、tools/call）；
 * 当 MCP 不可用时自动回退到进程内 ToolExecutor 直连，保证对话不中断。
 */
@Slf4j
@Component
public class ToolGateway {

    private final McpClient mcpClient;
    private final ToolExecutor toolExecutor;
    private final AgentProperties properties;
    private final MeterRegistry meterRegistry;

    public ToolGateway(McpClient mcpClient, ToolExecutor toolExecutor, AgentProperties properties,
                       MeterRegistry meterRegistry) {
        this.mcpClient = mcpClient;
        this.toolExecutor = toolExecutor;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
    }

    public List<Map<String, Object>> requestSpecs() {
        if (properties.isMcpEnabled()) {
            try {
                List<Map<String, Object>> specs = mcpClient.openAiToolSpecs();
                if (!specs.isEmpty()) {
                    return specs;
                }
            } catch (Exception e) {
                log.warn("MCP tools/list 失败，回退本地工具定义: {}", e.getMessage());
                mcpClient.reset();
            }
        }
        return toolExecutor.requestSpecs();
    }

    public ToolExecution execute(String name, String argsJson, ChatIdentity identity) {
        if (properties.isMcpEnabled()) {
            try {
                ToolExecution execution = mcpClient.callTool(name, argsJson, identity);
                meterRegistry.counter("aolo.agent.tool.calls", "mode", "mcp").increment();
                return execution;
            } catch (Exception e) {
                log.warn("MCP tools/call 失败，回退本地执行: tool={}, err={}", name, e.getMessage());
                mcpClient.reset();
            }
        }
        meterRegistry.counter("aolo.agent.tool.calls", "mode", "local").increment();
        return toolExecutor.execute(name, argsJson, identity.toolContext());
    }

    public String labelOf(String name) {
        return toolExecutor.labelOf(name);
    }
}
