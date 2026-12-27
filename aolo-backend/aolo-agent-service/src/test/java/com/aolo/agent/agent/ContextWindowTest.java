package com.aolo.agent.agent;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对话上下文预算：token 估算、按预算/条数从最早消息开始裁剪、最新消息必保留。
 */
class ContextWindowTest {

    private static AgentMessage msg(String role, String content) {
        AgentMessage m = new AgentMessage();
        m.setRole(role);
        m.setContent(content);
        return m;
    }

    @Test
    void estimatesChineseAndAsciiTokens() {
        assertEquals(0, ContextWindow.estimateTokens(null));
        assertEquals(0, ContextWindow.estimateTokens(""));
        assertEquals(4, ContextWindow.estimateTokens("退款退货"));
        assertEquals(2, ContextWindow.estimateTokens("abcdefgh"));
        // 2 个中文字 + 4 个英文字符（1 token） + 1 个全角标点
        assertEquals(4, ContextWindow.estimateTokens("你好abcd，"));
    }

    @Test
    void keepsEverythingWhenWithinBudgetAndLimit() {
        List<AgentMessage> dialog = List.of(
                msg(AgentMessage.ROLE_USER, "你好"),
                msg(AgentMessage.ROLE_ASSISTANT, "您好，请问有什么可以帮您"),
                msg(AgentMessage.ROLE_USER, "怎么申请退款"));
        ContextWindow.TrimResult result = ContextWindow.trim(dialog, 20, 2400);
        assertFalse(result.trimmed());
        assertEquals(0, result.droppedCount());
        assertEquals(3, result.kept().size());
        assertEquals("怎么申请退款", result.kept().get(2).getContent());
    }

    @Test
    void dropsOldestMessagesWhenTokenBudgetExceeded() {
        List<AgentMessage> dialog = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            dialog.add(msg(i % 2 == 0 ? AgentMessage.ROLE_USER : AgentMessage.ROLE_ASSISTANT, String.format("消息%02d", i) + "内容".repeat(8)));
        }
        // 每条约 6 + 16 = 22 tokens；预算 50 只够保留最近 2 条
        ContextWindow.TrimResult result = ContextWindow.trim(dialog, 20, 50);
        assertTrue(result.trimmed());
        assertEquals(2, result.kept().size());
        assertEquals(4, result.droppedCount());
        assertTrue(result.kept().get(0).getContent().startsWith("消息04"));
        assertTrue(result.kept().get(1).getContent().startsWith("消息05"));
        assertTrue(result.estimatedTokens() <= 50);
    }

    @Test
    void respectsMessageCountLimit() {
        List<AgentMessage> dialog = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            dialog.add(msg(AgentMessage.ROLE_USER, "短消息" + i));
        }
        ContextWindow.TrimResult result = ContextWindow.trim(dialog, 5, 100000);
        assertTrue(result.trimmed());
        assertEquals(5, result.kept().size());
        assertEquals(7, result.droppedCount());
        assertTrue(result.kept().get(4).getContent().endsWith("11"));
    }

    @Test
    void alwaysKeepsLatestMessageEvenIfItExceedsBudget() {
        List<AgentMessage> dialog = List.of(
                msg(AgentMessage.ROLE_USER, "上一轮问题"),
                msg(AgentMessage.ROLE_ASSISTANT, "历史回答"),
                msg(AgentMessage.ROLE_USER, "很长的最新问题".repeat(50)));
        ContextWindow.TrimResult result = ContextWindow.trim(dialog, 20, 10);
        assertTrue(result.trimmed());
        assertEquals(1, result.kept().size());
        assertTrue(result.kept().get(0).getContent().startsWith("很长的最新问题"));
        assertEquals(2, result.droppedCount());
    }
}
