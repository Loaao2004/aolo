package com.aolo.agent.agent;

/**
 * 人工坐席相关纯函数：坐席展示名清洗、系统提示文案生成（便于单元测试与统一口径）。
 */
public final class HumanAgentSupport {

    public static final String DEFAULT_OPERATOR_NAME = "平台客服";
    public static final int MAX_OPERATOR_NAME_LENGTH = 24;

    private HumanAgentSupport() {
    }

    /**
     * 清洗平台传来的坐席展示名：去掉控制字符与首尾空白，空值回退为“平台客服”，超长截断。
     */
    public static String sanitizeOperatorName(String raw) {
        if (raw == null) {
            return DEFAULT_OPERATOR_NAME;
        }
        String cleaned = raw.replaceAll("[\\p{Cntrl}\\r\\n\\t]", " ").replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) {
            return DEFAULT_OPERATOR_NAME;
        }
        return cleaned.length() <= MAX_OPERATOR_NAME_LENGTH ? cleaned : cleaned.substring(0, MAX_OPERATOR_NAME_LENGTH);
    }

    public static String acceptNotice(String operatorName) {
        return "人工客服 " + sanitizeOperatorName(operatorName) + " 已接入，正在为您服务。";
    }

    public static String endByOperatorNotice() {
        return "人工客服已结束本次人工服务，已恢复智能客服。";
    }

    public static String endByBuyerNotice() {
        return "已结束人工服务，已恢复智能客服。";
    }

    public static String servingAck() {
        return "消息已发送给人工客服，请稍候。";
    }
}
