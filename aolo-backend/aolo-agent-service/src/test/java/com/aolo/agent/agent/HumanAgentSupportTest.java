package com.aolo.agent.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 人工坐席辅助：展示名清洗与系统提示文案。
 */
class HumanAgentSupportTest {

    @Test
    void sanitizesOperatorNameWithFallbackAndTruncation() {
        assertEquals("平台客服", HumanAgentSupport.sanitizeOperatorName(null));
        assertEquals("平台客服", HumanAgentSupport.sanitizeOperatorName("   "));
        assertEquals("admin", HumanAgentSupport.sanitizeOperatorName("  admin \n"));
        assertEquals("张 三", HumanAgentSupport.sanitizeOperatorName("张\t三"));
        String longName = "坐席".repeat(20);
        assertEquals(HumanAgentSupport.MAX_OPERATOR_NAME_LENGTH, HumanAgentSupport.sanitizeOperatorName(longName).length());
    }

    @Test
    void buildsHumanServiceNotices() {
        assertEquals("人工客服 admin 已接入，正在为您服务。", HumanAgentSupport.acceptNotice("admin"));
        assertEquals("人工客服 平台客服 已接入，正在为您服务。", HumanAgentSupport.acceptNotice(null));
        assertTrue(HumanAgentSupport.endByOperatorNotice().contains("已恢复智能客服"));
        assertTrue(HumanAgentSupport.endByBuyerNotice().contains("已结束人工服务"));
        assertTrue(HumanAgentSupport.servingAck().contains("人工客服"));
    }
}
