package com.aolo.agent.mcp;

import com.aolo.agent.agent.ChatIdentity;
import com.aolo.agent.agent.IdentityResolver;
import com.aolo.agent.tools.ToolExecution;
import com.aolo.agent.tools.ToolExecutor;
import com.aolo.agent.web.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP Server（JSON-RPC 2.0 over Streamable HTTP）：
 * 把商品、订单、售后、优惠券等只读工具按 MCP 协议暴露，支持 initialize / notifications/initialized /
 * ping / tools/list / tools/call。身份通过 Authorization: Bearer（买家 Token）或 X-Guest-Id 透传，
 * 个人数据工具仍由买家自己的 Token 调业务接口；未携带身份时按匿名游客处理（个人工具返回 NEED_LOGIN）。
 */
@RestController
@RequestMapping("/api/agent/mcp")
public class McpServerController {

    private static final String PROTOCOL_VERSION = "2025-06-18";
    private static final String SERVER_NAME = "aolo-mcp-server";
    private static final String SERVER_VERSION = "1.0.0";

    private final ToolExecutor toolExecutor;
    private final IdentityResolver identityResolver;
    private final ObjectMapper objectMapper;

    public McpServerController(ToolExecutor toolExecutor, IdentityResolver identityResolver, ObjectMapper objectMapper) {
        this.toolExecutor = toolExecutor;
        this.identityResolver = identityResolver;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> handle(
            @RequestBody(required = false) JsonNode body,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId) {
        if (body == null || !body.isObject()) {
            return jsonRpcError(null, -32700, "Parse error");
        }
        JsonNode id = body.get("id");
        String method = body.path("method").asText("");
        if (method.isBlank()) {
            return jsonRpcError(id, -32600, "Invalid Request");
        }
        // JSON-RPC 通知（无 id）：初始化完成通知按 MCP 规范返回 202 Accepted
        if (id == null || id.isNull()) {
            if (method.startsWith("notifications/")) {
                return ResponseEntity.status(202).build();
            }
            return jsonRpcError(null, -32601, "Method not found: " + method);
        }
        JsonNode params = body.path("params");
        return switch (method) {
            case "initialize" -> jsonRpcResult(id, initializeResult(params));
            case "ping" -> jsonRpcResult(id, Map.of());
            case "tools/list" -> jsonRpcResult(id, Map.of("tools", toolExecutor.mcpToolDefinitions()));
            case "tools/call" -> toolsCall(id, params, authorization, guestId);
            default -> jsonRpcError(id, -32601, "Method not found: " + method);
        };
    }

    private Map<String, Object> initializeResult(JsonNode params) {
        String requested = params.path("protocolVersion").asText("");
        Map<String, Object> toolsCapability = new LinkedHashMap<>();
        toolsCapability.put("listChanged", false);
        Map<String, Object> capabilities = new LinkedHashMap<>();
        capabilities.put("tools", toolsCapability);
        Map<String, Object> serverInfo = new LinkedHashMap<>();
        serverInfo.put("name", SERVER_NAME);
        serverInfo.put("title", "Aolo 电商智能客服 MCP Server");
        serverInfo.put("version", SERVER_VERSION);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocolVersion", requested.isBlank() ? PROTOCOL_VERSION : requested);
        result.put("capabilities", capabilities);
        result.put("serverInfo", serverInfo);
        result.put("instructions", "Aolo 商城只读工具集：支持商品搜索、订单、售后、优惠券、秒杀活动查询；个人数据工具需在 HTTP 头携带买家 Authorization: Bearer <token>。");
        return result;
    }

    private ResponseEntity<Map<String, Object>> toolsCall(JsonNode id, JsonNode params,
                                                         String authorization, String guestId) {
        String name = params.path("name").asText("");
        if (name.isBlank() || !toolExecutor.hasTool(name)) {
            return jsonRpcError(id, -32602, "Unknown tool: " + name);
        }
        JsonNode arguments = params.get("arguments");
        String argsJson = "{}";
        if (arguments != null && !arguments.isNull() && arguments.isObject()) {
            try {
                argsJson = objectMapper.writeValueAsString(arguments);
            } catch (Exception ignored) {
                argsJson = "{}";
            }
        }
        ChatIdentity identity;
        try {
            identity = identityResolver.resolve(authorization, guestId);
        } catch (BizException e) {
            identity = new ChatIdentity(null, null, "mcp-anonymous");
        }
        ToolExecution execution = toolExecutor.execute(name, argsJson, identity.toolContext());

        List<Map<String, Object>> links = new ArrayList<>();
        for (var link : execution.links()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("label", link.label());
            item.put("url", link.url());
            links.add(item);
        }
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("resultForModel", execution.resultForModel());
        structured.put("rawResult", execution.rawResult());
        structured.put("links", links);
        structured.put("needLogin", execution.needLogin());

        Map<String, Object> content = new LinkedHashMap<>();
        content.put("type", "text");
        content.put("text", execution.resultForModel());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", List.of(content));
        result.put("structuredContent", structured);
        result.put("isError", false);
        return jsonRpcResult(id, result);
    }

    private ResponseEntity<Map<String, Object>> jsonRpcResult(JsonNode id, Object result) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("result", result);
        return ResponseEntity.ok(response);
    }

    private ResponseEntity<Map<String, Object>> jsonRpcError(JsonNode id, int code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("error", error);
        return ResponseEntity.ok(response);
    }
}
