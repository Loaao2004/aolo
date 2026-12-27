package com.aolo.agent.llm;

import com.aolo.agent.provider.Provider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * OpenAI 兼容 /chat/completions 客户端：流式对话（含 tools/tool_calls 增量累积）与测试连接。
 * 不绑定具体厂商，baseUrl / model / apiKey / timeout 均来自平台端配置。
 */
@Component
public class LlmClient {

    private final ObjectMapper mapper;
    private final HttpClient httpClient;
    private final ScheduledExecutorService closerScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "llm-stream-closer");
        t.setDaemon(true);
        return t;
    });

    public LlmClient(ObjectMapper mapper) {
        this.mapper = mapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    public record ToolCall(String id, String name, String arguments) {
    }

    public record TestResult(boolean ok, long latencyMs, String message) {
    }

    public static class StreamResult {
        public final StringBuilder content = new StringBuilder();
        public final List<ToolCall> toolCalls = new ArrayList<>();
        public int promptTokens;
        public int completionTokens;
    }

    /**
     * 流式调用模型；每收到文本增量回调 onDelta。超时或异常抛 LlmException。
     */
    public StreamResult streamChat(Provider provider, String apiKey, List<Map<String, Object>> messages,
                                   List<Map<String, Object>> tools, Consumer<String> onDelta, long deadlineNanos) {
        if (System.nanoTime() > deadlineNanos) {
            throw new LlmException("模型响应超时");
        }
        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("model", provider.getModel());
            body.put("stream", true);
            body.put("temperature", 0.3);
            body.put("messages", messages);
            if (tools != null && !tools.isEmpty()) {
                body.put("tools", tools);
                body.put("tool_choice", "auto");
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint(provider)))
                    .timeout(Duration.ofMillis(Math.max(1000, provider.getTimeoutMs())))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() / 100 != 2) {
                String err = readSnippet(response.body());
                throw new LlmException("模型接口返回 HTTP " + response.statusCode() + "：" + err);
            }
            return parseStream(response.body(), onDelta, deadlineNanos);
        } catch (LlmException e) {
            throw e;
        } catch (HttpTimeoutException e) {
            throw new LlmException("模型响应超时", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("模型调用被中断", e);
        } catch (IOException e) {
            if (System.nanoTime() > deadlineNanos) {
                throw new LlmException("模型响应超时", e);
            }
            throw new LlmException("模型调用失败：" + e.getMessage(), e);
        } catch (Exception e) {
            throw new LlmException("模型调用异常：" + e.getMessage(), e);
        }
    }

    /**
     * 测试连接：发送最小非流式请求，返回耗时与结果说明（不抛异常）。
     */
    public TestResult testConnection(Provider provider, String apiKey) {
        long start = System.nanoTime();
        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("model", provider.getModel());
            body.put("stream", false);
            body.put("max_tokens", 16);
            body.put("messages", List.of(Map.of("role", "user", "content", "ping")));
            long timeoutMs = Math.min(Math.max(1000, provider.getTimeoutMs()), 15000);
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint(provider)))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long latency = (System.nanoTime() - start) / 1_000_000;
            if (response.statusCode() / 100 != 2) {
                return new TestResult(false, latency, "HTTP " + response.statusCode() + "：" + snippet(response.body()));
            }
            JsonNode root = mapper.readTree(response.body());
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                return new TestResult(false, latency, "响应格式异常：缺少 choices");
            }
            return new TestResult(true, latency, "连接成功，模型响应正常");
        } catch (HttpTimeoutException e) {
            return new TestResult(false, elapsedMs(start), "连接超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new TestResult(false, elapsedMs(start), "调用被中断");
        } catch (Exception e) {
            return new TestResult(false, elapsedMs(start), "连接失败：" + e.getMessage());
        }
    }

    private StreamResult parseStream(InputStream body, Consumer<String> onDelta, long deadlineNanos) throws IOException {
        StreamResult result = new StreamResult();
        Map<Integer, ToolCallBuilder> toolBuilders = new TreeMap<>();
        long remainingMs = Math.max(1, (deadlineNanos - System.nanoTime()) / 1_000_000);
        ScheduledFuture<?> closer = closerScheduler.schedule(() -> {
            try {
                body.close();
            } catch (IOException ignored) {
                // 截止时间到达，关闭流以中断阻塞读取
            }
        }, remainingMs, TimeUnit.MILLISECONDS);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (System.nanoTime() > deadlineNanos) {
                    throw new LlmException("模型响应超时");
                }
                String trimmed = line.trim();
                if (!trimmed.startsWith("data:")) {
                    continue;
                }
                String data = trimmed.substring(5).trim();
                if (data.isEmpty()) {
                    continue;
                }
                if ("[DONE]".equals(data)) {
                    break;
                }
                JsonNode chunk;
                try {
                    chunk = mapper.readTree(data);
                } catch (Exception e) {
                    continue;
                }
                if (chunk.has("error")) {
                    throw new LlmException("模型返回错误：" + chunk.path("error").path("message").asText("unknown"));
                }
                JsonNode usage = chunk.get("usage");
                if (usage != null && !usage.isNull()) {
                    if (usage.hasNonNull("prompt_tokens")) {
                        result.promptTokens = usage.get("prompt_tokens").asInt();
                    }
                    if (usage.hasNonNull("completion_tokens")) {
                        result.completionTokens = usage.get("completion_tokens").asInt();
                    }
                }
                JsonNode choices = chunk.path("choices");
                if (!choices.isArray() || choices.isEmpty()) {
                    continue;
                }
                JsonNode delta = choices.get(0).path("delta");
                JsonNode contentNode = delta.get("content");
                if (contentNode != null && contentNode.isTextual()) {
                    String text = contentNode.asText();
                    if (!text.isEmpty()) {
                        result.content.append(text);
                        onDelta.accept(text);
                    }
                }
                JsonNode toolCalls = delta.get("tool_calls");
                if (toolCalls != null && toolCalls.isArray()) {
                    for (JsonNode tc : toolCalls) {
                        int index = tc.path("index").asInt(0);
                        ToolCallBuilder builder = toolBuilders.computeIfAbsent(index, k -> new ToolCallBuilder());
                        if (tc.hasNonNull("id")) {
                            builder.id = tc.get("id").asText();
                        }
                        JsonNode fn = tc.path("function");
                        if (fn.hasNonNull("name")) {
                            builder.name.append(fn.get("name").asText());
                        }
                        if (fn.hasNonNull("arguments")) {
                            builder.arguments.append(fn.get("arguments").asText());
                        }
                    }
                }
            }
        } catch (LlmException e) {
            throw e;
        } catch (IOException e) {
            if (System.nanoTime() > deadlineNanos) {
                throw new LlmException("模型响应超时", e);
            }
            throw new LlmException("模型流式响应中断：" + e.getMessage(), e);
        } finally {
            closer.cancel(false);
        }
        for (Map.Entry<Integer, ToolCallBuilder> entry : toolBuilders.entrySet()) {
            ToolCallBuilder b = entry.getValue();
            if (!b.name.isEmpty()) {
                String id = b.id == null || b.id.isBlank() ? "call_" + entry.getKey() : b.id;
                result.toolCalls.add(new ToolCall(id, b.name.toString(), b.arguments.toString()));
            }
        }
        return result;
    }

    private String endpoint(Provider provider) {
        String base = provider.getBaseUrl();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/chat/completions";
    }

    private String readSnippet(InputStream stream) {
        try (InputStream in = stream) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[512];
            int total = 0;
            int n;
            while (total < 1024 && (n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                total += n;
            }
            return snippet(out.toString(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return "";
        }
    }

    private static String snippet(String text) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 160 ? oneLine.substring(0, 160) + "..." : oneLine;
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static class ToolCallBuilder {
        private String id;
        private final StringBuilder name = new StringBuilder();
        private final StringBuilder arguments = new StringBuilder();
    }
}
