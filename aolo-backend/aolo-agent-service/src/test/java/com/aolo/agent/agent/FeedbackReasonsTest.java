package com.aolo.agent.agent;

import com.aolo.agent.web.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 点踩原因枚举：合法值标准化、空白表示未选原因、非法值拒绝、中文标签映射。
 */
class FeedbackReasonsTest {

    @Test
    void normalizesValidReasons() {
        assertEquals("WRONG_INTENT", FeedbackReasons.normalize("WRONG_INTENT"));
        assertEquals("INACCURATE", FeedbackReasons.normalize(" inaccurate "));
        assertEquals("NOT_FOUND", FeedbackReasons.normalize("not_found"));
        assertEquals("OTHER", FeedbackReasons.normalize("OTHER"));
    }

    @Test
    void blankReasonMeansUnspecified() {
        assertNull(FeedbackReasons.normalize(null));
        assertNull(FeedbackReasons.normalize(""));
        assertNull(FeedbackReasons.normalize("   "));
    }

    @Test
    void rejectsUnknownReasonWithBadRequest() {
        BizException ex = assertThrows(BizException.class, () -> FeedbackReasons.normalize("TOO_EXPENSIVE"));
        assertEquals(400, ex.getCode());
    }

    @Test
    void mapsReasonsToChineseLabels() {
        assertEquals("答非所问", FeedbackReasons.labelOf("WRONG_INTENT"));
        assertEquals("信息不准", FeedbackReasons.labelOf("INACCURATE"));
        assertEquals("没查到", FeedbackReasons.labelOf("NOT_FOUND"));
        assertEquals("其他", FeedbackReasons.labelOf("OTHER"));
        assertNull(FeedbackReasons.labelOf(null));
        assertEquals("UNKNOWN_CODE", FeedbackReasons.labelOf("UNKNOWN_CODE"));
    }
}
