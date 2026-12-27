package com.aolo.agent.agent;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话摘要辅助：提示词拼装、模型输出清洗与提取式兜底摘要。
 */
class ConversationSummaryTest {

    private static AgentMessage msg(String role, String content) {
        AgentMessage m = new AgentMessage();
        m.setRole(role);
        m.setContent(content);
        return m;
    }

    @Test
    void buildsPromptWithPreviousSummaryAndNewMessages() {
        String prompt = ConversationSummary.buildUserPrompt("用户之前问过退款",
                List.of(msg(AgentMessage.ROLE_USER, "怎么申请售后"), msg(AgentMessage.ROLE_ASSISTANT, "可在订单详情发起售后")));
        assertTrue(prompt.contains("已有摘要：用户之前问过退款"));
        assertTrue(prompt.contains("用户：怎么申请售后"));
        assertTrue(prompt.contains("客服：可在订单详情发起售后"));
        assertTrue(ConversationSummary.buildUserPrompt(null, List.of()).contains("（无）"));
    }

    @Test
    void sanitizesModelOutputAndCapsLength() {
        assertNull(ConversationSummary.sanitize(null));
        assertNull(ConversationSummary.sanitize("   \n\t "));
        assertEquals("用户咨询退款， 客服已指引。", ConversationSummary.sanitize("  用户咨询退款，\n客服已指引。  "));
        String longText = "摘".repeat(800);
        assertEquals(ConversationSummary.MAX_STORED_CHARS, ConversationSummary.sanitize(longText).length());
    }

    @Test
    void extractiveFallbackKeepsEarlyUserQuestionsAndCapsLength() {
        List<AgentMessage> dropped = new ArrayList<>();
        dropped.add(msg(AgentMessage.ROLE_USER, "我的订单到哪了"));
        dropped.add(msg(AgentMessage.ROLE_ASSISTANT, "您可以在订单详情查看物流"));
        dropped.add(msg(AgentMessage.ROLE_USER, "怎么申请退款或退货".repeat(10)));
        String summary = ConversationSummary.extractiveFallback("此前咨询过优惠券", dropped);
        assertTrue(summary.startsWith("此前咨询过优惠券；用户问过：我的订单到哪了"));
        assertTrue(summary.contains("客服答过：您可以在订单详情查看物流"));
        assertTrue(summary.length() <= ConversationSummary.MAX_EXTRACT_CHARS + 1, "兜底摘要应限制长度: " + summary.length());
        assertNull(ConversationSummary.extractiveFallback("  ", List.of()));
    }
}
