package com.aolo.agent.agent;

import com.aolo.agent.web.BizException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 点踩原因：固定枚举 + 中文标签，用于买家端点踩选原因与平台端原因分布 / 待优化问题展示。
 */
public final class FeedbackReasons {

    public static final String UNSPECIFIED = "UNSPECIFIED";

    private static final Map<String, String> LABELS;

    static {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("WRONG_INTENT", "答非所问");
        labels.put("INACCURATE", "信息不准");
        labels.put("NOT_FOUND", "没查到");
        labels.put("OTHER", "其他");
        LABELS = Collections.unmodifiableMap(labels);
    }

    private FeedbackReasons() {
    }

    /**
     * 校验并标准化点踩原因：空白返回 null（未选原因），非法值抛 400。
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String code = raw.trim().toUpperCase();
        if (!LABELS.containsKey(code)) {
            throw new BizException(400, "点踩原因不合法");
        }
        return code;
    }

    /** 原因编码转中文标签；未知编码原样返回，空值返回 null。 */
    public static String labelOf(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return LABELS.getOrDefault(code.trim().toUpperCase(), code);
    }
}
