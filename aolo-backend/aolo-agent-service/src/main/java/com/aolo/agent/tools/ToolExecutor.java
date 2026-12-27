package com.aolo.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 智能客服只读工具集：通过网关调用现有业务接口（个人数据用买家自己的 Token，权限校验仍留在原服务）。
 * 不提供任何写操作工具。
 */
@Slf4j
@Component
public class ToolExecutor {

    private static final int MODEL_RESULT_LIMIT = 4000;
    private static final int RAW_RESULT_LIMIT = 20000;
    private static final int PUBLIC_RESULT_LIMIT = 3200;
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "receiverName", "receiverPhone", "receiverAddress", "phone", "mobile", "idCard");

    private final ObjectMapper mapper;
    private final HttpClient httpClient;
    private final String gatewayBaseUrl;
    private final Map<String, ToolDef> tools = new LinkedHashMap<>();

    public ToolExecutor(ObjectMapper mapper,
                        @Value("${aolo.gateway.base-url:http://127.0.0.1:8081}") String gatewayBaseUrl) {
        this.mapper = mapper;
        this.gatewayBaseUrl = gatewayBaseUrl.endsWith("/")
                ? gatewayBaseUrl.substring(0, gatewayBaseUrl.length() - 1) : gatewayBaseUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        registerTools();
    }

    public List<Map<String, Object>> requestSpecs() {
        List<Map<String, Object>> specs = new ArrayList<>();
        for (ToolDef def : tools.values()) {
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", def.name());
            function.put("description", def.description());
            function.put("parameters", def.parameters());
            specs.add(Map.of("type", "function", "function", function));
        }
        return specs;
    }

    public String labelOf(String name) {
        ToolDef def = tools.get(name);
        return def == null ? name : def.label();
    }

    public boolean hasTool(String name) {
        return tools.containsKey(name);
    }

    /** MCP tools/list 返回的工具定义（name / description / inputSchema）。 */
    public List<Map<String, Object>> mcpToolDefinitions() {
        List<Map<String, Object>> definitions = new ArrayList<>();
        for (ToolDef def : tools.values()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", def.name());
            item.put("description", def.description());
            item.put("inputSchema", def.parameters());
            definitions.add(item);
        }
        return definitions;
    }

    public ToolExecution execute(String name, String argsJson, ToolContext ctx) {
        ToolDef def = tools.get(name);
        if (def == null) {
            return error("UNKNOWN_TOOL", "未知工具：" + name, false);
        }
        if (def.requiresLogin() && (ctx == null || !ctx.isMember())) {
            return needLogin();
        }
        JsonNode args;
        try {
            args = argsJson == null || argsJson.isBlank() ? mapper.createObjectNode() : mapper.readTree(argsJson);
            if (!args.isObject()) {
                args = mapper.createObjectNode();
            }
        } catch (Exception e) {
            args = mapper.createObjectNode();
        }
        try {
            ToolExecution execution = def.handler().execute(ctx, (ObjectNode) args);
            String resultForModel = execution.resultForModel();
            if (resultForModel.length() > MODEL_RESULT_LIMIT) {
                resultForModel = resultForModel.substring(0, MODEL_RESULT_LIMIT) + "…(结果过长已截断)";
            }
            String raw = execution.rawResult() == null ? resultForModel : execution.rawResult();
            if (raw.length() > RAW_RESULT_LIMIT) {
                raw = raw.substring(0, RAW_RESULT_LIMIT) + "…(已截断)";
            }
            return new ToolExecution(resultForModel, raw, execution.links(), execution.needLogin());
        } catch (NeedLoginException e) {
            return needLogin();
        } catch (ToolCallException e) {
            log.warn("工具 {} 调用失败: {}", name, e.getMessage());
            return error("TOOL_FAILED", e.getMessage(), false);
        } catch (Exception e) {
            log.warn("工具 {} 执行异常: {}", name, e.toString());
            return error("TOOL_FAILED", "查询服务暂不可用，请稍后再试", false);
        }
    }

    // ==================== 工具注册 ====================

    private void registerTools() {
        tools.put("searchProducts", def("searchProducts", "正在搜索商品…", false,
                "按关键词、分类或价格区间搜索在售商品，返回精简商品列表与商品详情页链接。",
                schema("""
                        {
                          "type": "object",
                          "properties": {
                            "keyword": {"type": "string", "description": "搜索关键词，如 耳机、手机、连衣裙"},
                            "categoryId": {"type": "integer", "description": "分类 ID，可选"},
                            "minPrice": {"type": "number", "description": "最低价，可选"},
                            "maxPrice": {"type": "number", "description": "最高价，可选"},
                            "sort": {"type": "string", "description": "排序：latest/priceAsc/priceDesc/sales，可选"}
                          },
                          "required": []
                        }
                        """),
                this::searchProducts));

        tools.put("getProductDetail", def("getProductDetail", "正在查看商品详情…", false,
                "查询指定商品 ID 的详情（价格、SKU、店铺等）。",
                schema("""
                        {
                          "type": "object",
                          "properties": {
                            "id": {"type": "integer", "description": "商品 ID"}
                          },
                          "required": ["id"]
                        }
                        """),
                this::getProductDetail));

        tools.put("listOngoingSeckill", def("listOngoingSeckill", "正在查询秒杀活动…", false,
                "查询当前正在进行或即将开始的限时秒杀活动。",
                schema("""
                        {"type": "object", "properties": {}, "required": []}
                        """),
                this::listOngoingSeckill));

        tools.put("listBanners", def("listBanners", "正在查询平台活动…", false,
                "查询商城首页的活动 Banner 与公告。",
                schema("""
                        {"type": "object", "properties": {}, "required": []}
                        """),
                this::listBanners));

        tools.put("listMyOrders", def("listMyOrders", "正在查询您的订单…", true,
                "查询当前登录买家的最近订单（订单号、状态、金额、商品等），可按状态筛选。",
                schema("""
                        {
                          "type": "object",
                          "properties": {
                            "status": {"type": "string", "description": "订单状态，可选，如 PENDING_PAYMENT/PAID/SHIPPED/COMPLETED/CANCELLED"}
                          },
                          "required": []
                        }
                        """),
                this::listMyOrders));

        tools.put("getOrderDetail", def("getOrderDetail", "正在查询订单详情…", true,
                "按订单号查询当前登录买家的订单详情与子单/发货状态。",
                schema("""
                        {
                          "type": "object",
                          "properties": {
                            "orderNo": {"type": "string", "description": "订单号"}
                          },
                          "required": ["orderNo"]
                        }
                        """),
                this::getOrderDetail));

        tools.put("listMyAfterSales", def("listMyAfterSales", "正在查询您的售后记录…", true,
                "查询当前登录买家的售后/退款记录（售后号、订单号、类型、状态、退款金额等）。",
                schema("""
                        {
                          "type": "object",
                          "properties": {
                            "status": {"type": "string", "description": "售后状态，可选"}
                          },
                          "required": []
                        }
                        """),
                this::listMyAfterSales));

        tools.put("getAfterSaleDetail", def("getAfterSaleDetail", "正在查询售后详情…", true,
                "按售后号查询当前登录买家的售后处理进度与退款信息。",
                schema("""
                        {
                          "type": "object",
                          "properties": {
                            "afterSaleNo": {"type": "string", "description": "售后单号"}
                          },
                          "required": ["afterSaleNo"]
                        }
                        """),
                this::getAfterSaleDetail));

        tools.put("listMyCoupons", def("listMyCoupons", "正在查询您的优惠券…", true,
                "查询当前登录买家已领取的优惠券（面额、门槛、有效期、状态）。",
                schema("""
                        {
                          "type": "object",
                          "properties": {
                            "status": {"type": "string", "description": "优惠券状态，可选，如 UNUSED/USED/EXPIRED"}
                          },
                          "required": []
                        }
                        """),
                this::listMyCoupons));

        tools.put("listAvailableCoupons", def("listAvailableCoupons", "正在查询可领取的优惠券…", true,
                "查询当前登录买家可领取的优惠券列表。",
                schema("""
                        {"type": "object", "properties": {}, "required": []}
                        """),
                this::listAvailableCoupons));
    }

    // ==================== 工具实现 ====================

    private ToolExecution searchProducts(ToolContext ctx, ObjectNode args) throws Exception {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("pageNum", "1");
        int pageSize = clampInt(args.path("pageSize").asInt(5), 1, 8);
        q.put("pageSize", String.valueOf(pageSize));
        putIfPresent(q, "keyword", text(args, "keyword"));
        putIfPresent(q, "categoryId", text(args, "categoryId"));
        putIfPresent(q, "minPrice", text(args, "minPrice"));
        putIfPresent(q, "maxPrice", text(args, "maxPrice"));
        putIfPresent(q, "sort", text(args, "sort"));
        JsonNode data = getData("/api/public/products" + query(q), null);
        ArrayNode items = mapper.createArrayNode();
        List<ActionLink> links = new ArrayList<>();
        JsonNode list = data.path("list");
        if (list.isArray()) {
            int count = 0;
            for (JsonNode item : list) {
                if (count++ >= pageSize) {
                    break;
                }
                ObjectNode card = mapper.createObjectNode();
                for (String field : List.of("id", "name", "subtitle", "minPrice", "maxPrice", "storeName")) {
                    if (item.hasNonNull(field)) {
                        card.set(field, item.get(field));
                    }
                }
                items.add(card);
                if (item.hasNonNull("id") && links.size() < 3) {
                    String name = item.path("name").asText("商品");
                    links.add(new ActionLink(shortLabel("查看 " + name, 16), "/products/" + item.path("id").asLong()));
                }
            }
        }
        links.add(new ActionLink("全部商品", "/products"));
        ObjectNode res = mapper.createObjectNode();
        res.put("ok", true);
        res.put("total", data.path("total").asLong(items.size()));
        res.set("items", items);
        return ok(res, links, false);
    }

    private ToolExecution getProductDetail(ToolContext ctx, ObjectNode args) throws Exception {
        long id = requireLong(args, "id");
        JsonNode data = getData("/api/public/products/" + id, null);
        return ok(withData(data, PUBLIC_RESULT_LIMIT), List.of(new ActionLink("查看商品详情", "/products/" + id)), false);
    }

    private ToolExecution listOngoingSeckill(ToolContext ctx, ObjectNode args) throws Exception {
        JsonNode data = getData("/api/public/seckill/activities", null);
        JsonNode trimmed = limitArray(data, 12);
        return ok(withData(trimmed, PUBLIC_RESULT_LIMIT), List.of(new ActionLink("去秒杀会场", "/seckill")), false);
    }

    private ToolExecution listBanners(ToolContext ctx, ObjectNode args) throws Exception {
        JsonNode data = getData("/api/public/banners", null);
        return ok(withData(limitArray(data, 8), PUBLIC_RESULT_LIMIT),
                List.of(new ActionLink("回到首页", "/")), false);
    }

    private ToolExecution listMyOrders(ToolContext ctx, ObjectNode args) throws Exception {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("pageNum", "1");
        q.put("pageSize", "5");
        putIfPresent(q, "status", text(args, "status"));
        JsonNode data = getData("/api/member/orders" + query(q), ctx.memberToken());
        ObjectNode res = mapper.createObjectNode();
        res.put("ok", true);
        res.put("total", data.path("total").asLong());
        ArrayNode list = mapper.createArrayNode();
        List<ActionLink> links = new ArrayList<>();
        links.add(new ActionLink("全部订单", "/orders"));
        JsonNode rows = data.path("list");
        if (rows.isArray()) {
            int count = 0;
            for (JsonNode row : rows) {
                if (count++ >= 5) {
                    break;
                }
                JsonNode clean = stripSensitive(row);
                list.add(clean);
                if (row.hasNonNull("orderNo") && links.size() < 4) {
                    String no = row.path("orderNo").asText();
                    links.add(new ActionLink("订单 " + tail(no, 10), "/orders/" + no));
                }
            }
        }
        res.set("items", list);
        return ok(res, links, false);
    }

    private ToolExecution getOrderDetail(ToolContext ctx, ObjectNode args) throws Exception {
        String orderNo = requireSafeNo(args, "orderNo");
        JsonNode data = getData("/api/member/orders/" + enc(orderNo), ctx.memberToken());
        JsonNode clean = stripSensitive(data);
        return ok(withData(clean, MODEL_RESULT_LIMIT + 200),
                List.of(new ActionLink("查看订单详情", "/orders/" + orderNo)), false);
    }

    private ToolExecution listMyAfterSales(ToolContext ctx, ObjectNode args) throws Exception {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("pageNum", "1");
        q.put("pageSize", "5");
        putIfPresent(q, "status", text(args, "status"));
        JsonNode data = getData("/api/member/after-sales" + query(q), ctx.memberToken());
        ObjectNode res = mapper.createObjectNode();
        res.put("ok", true);
        res.put("total", data.path("total").asLong());
        ArrayNode list = mapper.createArrayNode();
        List<ActionLink> links = new ArrayList<>();
        links.add(new ActionLink("退款售后", "/after-sales"));
        JsonNode rows = data.path("list");
        if (rows.isArray()) {
            int count = 0;
            for (JsonNode row : rows) {
                if (count++ >= 5) {
                    break;
                }
                ObjectNode item = mapper.createObjectNode();
                for (String field : List.of("afterSaleNo", "orderNo", "type", "status", "reason", "refundAmount",
                        "createTime", "updateTime", "pendingHours", "slaLevel", "itemCount", "storeName")) {
                    if (row.hasNonNull(field)) {
                        item.set(field, row.get(field));
                    }
                }
                list.add(item);
                if (row.hasNonNull("afterSaleNo") && links.size() < 4) {
                    String no = row.path("afterSaleNo").asText();
                    links.add(new ActionLink("售后 " + tail(no, 10), "/after-sales/" + no));
                }
            }
        }
        res.set("items", list);
        return ok(res, links, false);
    }

    private ToolExecution getAfterSaleDetail(ToolContext ctx, ObjectNode args) throws Exception {
        String afterSaleNo = requireSafeNo(args, "afterSaleNo");
        JsonNode data = getData("/api/member/after-sales/" + enc(afterSaleNo), ctx.memberToken());
        JsonNode clean = stripSensitive(data);
        return ok(withData(clean, MODEL_RESULT_LIMIT + 200),
                List.of(new ActionLink("查看售后详情", "/after-sales/" + afterSaleNo)), false);
    }

    private ToolExecution listMyCoupons(ToolContext ctx, ObjectNode args) throws Exception {
        Map<String, String> q = new LinkedHashMap<>();
        putIfPresent(q, "status", text(args, "status"));
        JsonNode data = getData("/api/member/coupons" + query(q), ctx.memberToken());
        JsonNode trimmed = limitArray(data, 12);
        return ok(withData(trimmed, PUBLIC_RESULT_LIMIT),
                List.of(new ActionLink("我的优惠券", "/coupons")), false);
    }

    private ToolExecution listAvailableCoupons(ToolContext ctx, ObjectNode args) throws Exception {
        JsonNode data = getData("/api/member/coupons/available", ctx.memberToken());
        JsonNode trimmed = limitArray(data, 12);
        return ok(withData(trimmed, PUBLIC_RESULT_LIMIT),
                List.of(new ActionLink("去领券中心", "/coupons")), false);
    }

    // ==================== 网关调用 ====================

    private JsonNode getData(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(gatewayBaseUrl + path))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json")
                .GET();
        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> response = httpClient.send(builder.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 401) {
            throw new NeedLoginException();
        }
        String bodyText = response.body();
        if (bodyText == null || bodyText.isBlank()) {
            throw new ToolCallException("业务接口返回为空");
        }
        JsonNode root;
        try {
            root = mapper.readTree(bodyText);
        } catch (Exception e) {
            throw new ToolCallException("业务接口响应格式异常");
        }
        int code = root.path("code").asInt(-1);
        if (code == 401) {
            throw new NeedLoginException();
        }
        if (code != 200) {
            String msg = root.path("msg").asText("业务接口返回错误");
            throw new ToolCallException(msg);
        }
        JsonNode data = root.get("data");
        return data == null ? mapper.nullNode() : data;
    }

    // ==================== 辅助 ====================

    private ToolExecution ok(JsonNode res, List<ActionLink> links, boolean needLogin) throws Exception {
        String raw = mapper.writeValueAsString(res);
        String resultForModel = raw.length() <= MODEL_RESULT_LIMIT
                ? raw : mapper.writeValueAsString(Map.of("ok", true, "dataText", raw.substring(0, MODEL_RESULT_LIMIT)));
        return new ToolExecution(resultForModel, raw, links, needLogin);
    }

    private ToolExecution needLogin() {
        String payload = "{\"error\":\"NEED_LOGIN\",\"message\":\"该操作需要先登录买家账号\"}";
        return new ToolExecution(payload, payload, List.of(new ActionLink("去登录", "/login")), true);
    }

    private ToolExecution error(String code, String message, boolean needLogin) {
        try {
            String payload = mapper.writeValueAsString(Map.of("error", code, "message", message));
            return new ToolExecution(payload, payload, List.of(), needLogin);
        } catch (Exception e) {
            return new ToolExecution("{\"error\":\"TOOL_FAILED\"}", "{\"error\":\"TOOL_FAILED\"}", List.of(), false);
        }
    }

    private JsonNode withData(JsonNode data, int limit) {
        ObjectNode res = mapper.createObjectNode();
        res.put("ok", true);
        try {
            String raw = mapper.writeValueAsString(data);
            if (raw.length() <= limit) {
                res.set("data", data);
            } else {
                res.put("dataText", raw.substring(0, limit));
            }
        } catch (Exception e) {
            res.put("dataText", String.valueOf(data));
        }
        return res;
    }

    /** 去除收件人等敏感字段，避免传入外部模型。 */
    private JsonNode stripSensitive(JsonNode node) {
        if (node == null || node.isNull()) {
            return mapper.nullNode();
        }
        if (node.isObject()) {
            ObjectNode copy = mapper.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                if (SENSITIVE_FIELDS.contains(entry.getKey())) {
                    continue;
                }
                copy.set(entry.getKey(), stripSensitive(entry.getValue()));
            }
            return copy;
        }
        if (node.isArray()) {
            ArrayNode arr = mapper.createArrayNode();
            for (JsonNode item : node) {
                arr.add(stripSensitive(item));
            }
            return arr;
        }
        return node;
    }

    private JsonNode limitArray(JsonNode data, int max) {
        if (data == null || !data.isArray() || data.size() <= max) {
            return data == null ? mapper.nullNode() : data;
        }
        ArrayNode arr = mapper.createArrayNode();
        int count = 0;
        for (JsonNode item : data) {
            if (count++ >= max) {
                break;
            }
            arr.add(item);
        }
        return arr;
    }

    private ObjectNode schema(String json) {
        try {
            return (ObjectNode) mapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException("工具 schema 解析失败", e);
        }
    }

    private ToolDef def(String name, String label, boolean requiresLogin, String description,
                        ObjectNode parameters, ToolHandler handler) {
        return new ToolDef(name, label, description, requiresLogin, parameters, handler);
    }

    private static String text(ObjectNode args, String field) {
        JsonNode node = args.get(field);
        if (node == null || node.isNull()) {
            return "";
        }
        return node.asText("").trim();
    }

    private static long requireLong(ObjectNode args, String field) {
        JsonNode node = args.get(field);
        if (node == null || !node.canConvertToLong() && !node.isTextual()) {
            throw new ToolCallException("缺少参数：" + field);
        }
        try {
            return Long.parseLong(node.asText().trim());
        } catch (Exception e) {
            throw new ToolCallException("参数格式错误：" + field);
        }
    }

    private static String requireSafeNo(ObjectNode args, String field) {
        String value = text(args, field);
        if (value.isEmpty() || value.length() > 64 || !value.matches("[A-Za-z0-9_-]+")) {
            throw new ToolCallException("单号格式错误：" + field);
        }
        return value;
    }

    private static void putIfPresent(Map<String, String> q, String key, String value) {
        if (value != null && !value.isBlank()) {
            q.put(key, value);
        }
    }

    private static String query(Map<String, String> params) {
        if (params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("?");
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (sb.length() > 1) {
                sb.append("&");
            }
            sb.append(enc(entry.getKey())).append("=").append(enc(entry.getValue()));
        }
        return sb.toString();
    }

    private static String enc(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String shortLabel(String label, int maxLength) {
        return label.length() <= maxLength ? label : label.substring(0, maxLength) + "…";
    }

    private static String tail(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(value.length() - maxLength);
    }

    // ==================== 内部类型 ====================

    @FunctionalInterface
    private interface ToolHandler {
        ToolExecution execute(ToolContext ctx, ObjectNode args) throws Exception;
    }

    private record ToolDef(String name, String label, String description, boolean requiresLogin,
                           JsonNode parameters, ToolHandler handler) {
    }

    private static class NeedLoginException extends RuntimeException {
    }

    private static class ToolCallException extends RuntimeException {
        ToolCallException(String message) {
            super(message);
        }
    }
}
