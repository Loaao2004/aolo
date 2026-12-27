package com.aolo.agent.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandoffDetectorTest {

    @Test
    void detectsHandoffKeywords() {
        assertTrue(HandoffDetector.wantsHuman("转人工"));
        assertTrue(HandoffDetector.wantsHuman("你好，我要转人工客服"));
        assertTrue(HandoffDetector.wantsHuman(" 找 人 工 ？"));
        assertTrue(HandoffDetector.wantsHuman("请帮我联系人工服务"));
        assertTrue(HandoffDetector.wantsHuman("需要人工"));
    }

    @Test
    void ignoresNormalQuestions() {
        assertFalse(HandoffDetector.wantsHuman("我的订单到哪了"));
        assertFalse(HandoffDetector.wantsHuman("怎么申请退款"));
        assertFalse(HandoffDetector.wantsHuman(""));
        assertFalse(HandoffDetector.wantsHuman(null));
    }
}
