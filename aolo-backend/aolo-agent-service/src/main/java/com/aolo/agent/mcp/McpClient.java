package com.aolo.agent.mcp;

import com.aolo.agent.agent.ChatIdentity;
import com.aolo.agent.tools.ActionLink;
import com.aolo.agent.tools.ToolExecution;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 轻量 MCP Client（JSON-RPC 2.0 over Streamable HTTP）：
 * initialize 握手 → notifications/initialized → tools/list 发现工具 → tools/call 调用工具；
 * 把 MCP 工具定义转换为 OpenAI Function Calling 的 tools 结构，并透传买家 Token / 游客标识。
 */
@Slf4j
@Component
public class McpClient {

    private static final String PROTOCOL_VERSION = "2025-06-18";
    private static final long TOOL_CACHE_MILLIS = 60_000L;

    private final ObjectMapper objectMapper;
    private final String endpoint;
    private final HttpClient httpClient;
    private final AtomicLong requestIds = new AtomicLong(1);

    private volatile boolean initialized;
    private volatile String negotiatedProtocol = PROTOCOL_VERSION;
    private volatile List<Map<String, Object>> cachedTools = List.of();
    private volatile long toolsFetchedAt;

    public McpClient(ObjectMapper objectMapper,
                     @Value("${app.agent.mcp-url:http://127.0.0.1:8087/api/agent/mcp}") String mcpUrl) {
        this.objectMapper = objectMapper;
        this.endpoint = mcpUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    /** 供 ToolGateway 转换为 OpenAI tools 结构。 */
    public List<Map<String, Object>> openAiToolSpecs() {
        List<Map<String, Object>> tools = listTools();
        List<Map<String, Object>> specs = new ArrayList<>(tools.size());
        for (Map<String, Object> tool : tools) {
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", tool.get("name"));
            function.put("description", tool.get("description"));
            function.put("parameters", tool.getOrDefault("inputSchema", Map.of("type", "object", "properties", Map.of())));
            Map<String, Object> spec = new LinkedHashMap<>();
            spec.put("type", "function");
            spec.put("function", function);
            specs.add(spec);
        }
        return specs;
    }

    /** MCP tools/list（带 60 秒缓存；nextCursor 分页完整拉取）。 */
    public List<Map<String, Object>> listTools() {
        long now = System.currentTimeMillis();
        if (!cachedTools.isEmpty() && now - toolsFetchedAt < TOOL_CACHE_MILLIS) {
            return cachedTools;
        }
        synchronized (this) {
            if (!cachedTools.isEmpty() && System.currentTimeMillis() - toolsFetchedAt < TOOL_CACHE_MILLIS) {
                return cachedTools;
            }
            ensureInitialized();
            List<Map<String, Object>> tools = new ArrayList<>();
            String cursor = null;
            int pages = 0;
            do {
                ObjectNode params = objectMapper.createObjectNode();
                if (cursor != null) {
                    params.put("cursor", cursor);
                }
                JsonNode result = rpc("tools/list", params, null);
                JsonNode list = result.path("tools");
                if (list.isArray()) {
                    for (JsonNode node : list) {
                        Map<String, Object> tool = objectMapper.convertValue(node, LinkedHashMap.class);
                        tools.add(tool);
                    }
                }
                cursor = result.hasNonNull("nextCursor") ? result.get("nextCursor").asText() : null;
                pages++;
            } while (cursor != null && !cursor.isBlank() && pages < 20);
            cachedTools = List.copyOf(tools);
            toolsFetchedAt = System.currentTimeMillis();
            return cachedTools;
        }
    }

    /** MCP tools/call：返回 MCP structuredContent（或纯文本 content）并还原为内部 ToolExecution。 */
    public ToolExecution callTool(String name, String argsJson, ChatIdentity identity) {
        ensureInitialized();
        ObjectNode params = objectMapper.createObjectNode();
        params.put("name", name);
        try {
            JsonNode args = argsJson == null || argsJson.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(argsJson);
            if (!args.isObject()) {
                args = objectMapper.createObjectNode();
            }
            params.set("arguments", args);
        } catch (Exception e) {
            params.set("arguments", objectMapper.createObjectNode());
        }
        JsonNode result = rpc("tools/call", params, identity);
        JsonNode structured = result.path("structuredContent");
        if (structured.isObject() && structured.hasNonNull("resultForModel")) {
            String resultForModel = structured.path("resultForModel").asText("");
            String raw = structured.hasNonNull("rawResult") ? structured.path("rawResult").asText("") : resultForModel;
            boolean needLogin = structured.path("needLogin").asBoolean(false);
            List<ActionLink> links = new ArrayList<>();
            JsonNode linkNodes = structured.path("links");
            if (linkNodes.isArray()) {
                for (JsonNode node : linkNodes) {
                    String label = node.path("label").asText("");
                    String url = node.path("url").asText("");
                    if (!label.isBlank() && !url.isBlank()) {
                        links.add(new ActionLink(label, url));
                    }
                }
            }
            return new ToolExecution(resultForModel, raw, links, needLogin);
        }
        // 兼容仅返回文本内容的 MCP Tool 实现
        String text = "";
        JsonNode content = result.path("content");
        if (content.isArray() && !content.isEmpty()) {
            text = content.get(0).path("text").asText("");
        }
        return new ToolExecution(text, text, List.of(), false);
    }

    public synchronized void reset() {
        initialized = false;
        cachedTools = List.of();
        toolsFetchedAt = 0L;
    }

    private synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        ObjectNode params = objectMapper.createObjectNode();
        params.put("protocolVersion", PROTOCOL_VERSION);
        params.set("capabilities", objectMapper.createObjectNode());
        ObjectNode clientInfo = objectMapper.createObjectNode();
        clientInfo.put("name", "aolo-agent-service");
        clientInfo.put("version", "1.0.0");
        params.set("clientInfo", clientInfo);
        JsonNode result = rpc("initialize", params, null);
        String protocol = result.path("protocolVersion").asText("");
        negotiatedProtocol = protocol.isBlank() ? PROTOCOL_VERSION : protocol;
        // 发送 initialized 通知（无 id，服务端返回 202）
        ObjectNode notification = objectMapper.createObjectNode();
        notification.put("jsonrpc", "2.0");
        notification.put("method", "notifications/initialized");
        send(notification, null, true);
        initialized = true;
        log.info("MCP 握手完成: server={}, protocol={}",
                result.path("serverInfo").path("name").asText("unknown"), negotiatedProtocol);
    }

    private JsonNode rpc(String method, JsonNode params, ChatIdentity identity) {
        ObjectNode request = objectMapper.createObjectNode();
        request.put("jsonrpc", "2.0");
        request.put("id", requestIds.getAndIncrement());
        request.put("method", method);
        if (params != null) {
            request.set("params", params);
        }
        HttpResponse<String> response = send(request, identity, false);
        if (response.statusCode() / 100 != 2) {
            throw new McpException("MCP HTTP " + response.statusCode());
        }
        try {
            JsonNode root = objectMapper.readTree(response.body() == null ? "" : response.body());
            if (root.has("error")) {
                throw new McpException("MCP error: " + root.path("error").path("message").asText("unknown"));
            }
            return root.path("result");
        } catch (McpException e) {
            throw e;
        } catch (Exception e) {
            throw new McpException("MCP 响应解析失败: " + e.getMessage());
        }
    }

    private HttpResponse<String> send(ObjectNode payload, ChatIdentity identity, boolean ignoreBody) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json, text/event-stream")
                    .header("MCP-Protocol-Version", negotiatedProtocol)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8));
            if (identity != null) {
                if (identity.memberToken() != null && !identity.memberToken().isBlank()) {
                    builder.header("Authorization", "Bearer " + identity.memberToken());
                }
                if (identity.guestId() != null && !identity.guestId().isBlank()) {
                    builder.header("X-Guest-Id", identity.guestId());
                }
            }
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (!ignoreBody && response.statusCode() / 100 != 2) {
                return response;
            }
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new McpException("MCP 调用被中断");
        } catch (Exception e) {
            throw new McpException("MCP 调用失败: " + e.getMessage());
        }
    }

    public static class McpException extends RuntimeException {
        public McpException(String message) {
            super(message);
        }
    }
}
