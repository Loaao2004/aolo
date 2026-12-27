package com.aolo.agent.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 对话上下文预算：按“最多条数上限 + 估算 token 预算”从最新消息向前保留历史，
 * 保证最新一条消息一定保留，避免长会话把提示词越拼越大。
 */
public final class ContextWindow {

    private ContextWindow() {
    }

    public record TrimResult(List<AgentMessage> kept, boolean trimmed, int droppedCount, int estimatedTokens) {
    }

    /**
     * 粗略估算 token：中日韩字符与全角标点按 1 token/字，其余字符按 4 字符 1 token（偏保守，防止超上下文）。
     */
    public static int estimateTokens(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int cjk = 0;
        int other = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean wide = (c >= 0x4E00 && c <= 0x9FFF) || (c >= 0x3000 && c <= 0x303F) || (c >= 0xFF00 && c <= 0xFFEF);
            if (wide) {
                cjk++;
            } else {
                other++;
            }
        }
        return cjk + (other + 3) / 4;
    }

    /**
     * 从最新消息向前保留：条数达到 maxMessages 或加入下一条会超出 tokenBudget 时停止；
     * 最新一条消息始终保留（即使本身超出预算），其余按原始时间顺序返回。
     */
    public static TrimResult trim(List<AgentMessage> dialog, int maxMessages, int tokenBudget) {
        if (dialog == null || dialog.isEmpty()) {
            return new TrimResult(List.of(), false, 0, 0);
        }
        int limit = Math.max(1, maxMessages);
        int budget = Math.max(1, tokenBudget);
        List<AgentMessage> keptReversed = new ArrayList<>();
        int tokens = 0;
        for (int i = dialog.size() - 1; i >= 0; i--) {
            AgentMessage message = dialog.get(i);
            int cost = estimateTokens(message.getContent());
            if (!keptReversed.isEmpty()) {
                if (keptReversed.size() >= limit || tokens + cost > budget) {
                    break;
                }
            }
            keptReversed.add(message);
            tokens += cost;
        }
        Collections.reverse(keptReversed);
        int dropped = dialog.size() - keptReversed.size();
        return new TrimResult(keptReversed, dropped > 0, dropped, tokens);
    }
}
