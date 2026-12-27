package com.aolo.agent.agent;

import java.util.List;

/**
 * 转人工关键词检测（确定性规则，不经过模型）。
 */
public final class HandoffDetector {

    private static final List<String> KEYWORDS = List.of(
            "转人工", "人工客服", "人工服务", "找人工", "要人工", "联系人工", "需要人工", "转接人工");

    private HandoffDetector() {
    }

    public static boolean wantsHuman(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String normalized = text.replaceAll("\\s+", "");
        for (String keyword : KEYWORDS) {
            if (normalized.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
