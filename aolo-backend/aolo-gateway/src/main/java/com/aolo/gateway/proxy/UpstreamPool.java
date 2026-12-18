package com.aolo.gateway.proxy;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 下游上游实例池（支持多实例水平扩展）+ 轮询选择。
 * 配置值支持逗号分隔（如 http://backend:8082,http://backend2:8082 或本机 http://127.0.0.1:18082,http://127.0.0.1:18084）；
 * 逐项去除空白与末尾斜杠并忽略空项，未配置时回退 fallback。
 */
public class UpstreamPool {

    private final List<String> upstreams;
    private final List<String> labels;
    private final AtomicInteger cursor = new AtomicInteger();

    public UpstreamPool(List<String> configured, String fallback) {
        List<String> normalized = new ArrayList<>();
        if (configured != null) {
            for (String value : configured) {
                if (value == null) {
                    continue;
                }
                for (String part : value.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) {
                        normalized.add(stripTrailingSlash(trimmed));
                    }
                }
            }
        }
        if (normalized.isEmpty()) {
            normalized.add(stripTrailingSlash(fallback));
        }
        this.upstreams = List.copyOf(normalized);
        List<String> tags = new ArrayList<>(normalized.size());
        for (String uri : upstreams) {
            String authority = null;
            try {
                authority = URI.create(uri).getAuthority();
            } catch (Exception ignored) {
                // 非法 URI 时退回原始值，仅用于指标标签
            }
            tags.add(authority == null || authority.isBlank() ? uri : authority);
        }
        this.labels = List.copyOf(tags);
    }

    public int size() {
        return upstreams.size();
    }

    /** 当前上游列表（规范化后只读；供 Phase 4.2 动态发现比较/测试使用）。 */
    public List<String> upstreams() {
        return upstreams;
    }

    public String uri(int index) {
        return upstreams.get(index);
    }

    /** 指标标签：上游 host:port（低基数）；解析失败时退回原始 URI。 */
    public String label(int index) {
        return labels.get(index);
    }

    /** 轮询下一个起始下标（请求级轮询，均匀分布）。 */
    public int nextIndex() {
        return Math.floorMod(cursor.getAndIncrement(), upstreams.size());
    }

    private static String stripTrailingSlash(String uri) {
        return uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
    }
}
