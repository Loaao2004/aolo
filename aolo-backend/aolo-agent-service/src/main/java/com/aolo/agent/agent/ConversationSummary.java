package com.aolo.agent.agent;

import java.util.ArrayList;
import java.util.List;

/**
 * 会话摘要辅助：构造摘要提示词、清洗模型输出、在模型摘要失败时生成提取式兜底摘要。
 */
public final class ConversationSummary {

    /** 摘要任务系统提示词标记：便于测试 mock 与日志识别，同时约束模型输出。 */
    public static final String TASK_MARKER = "【摘要任务】";

    public static final int MAX_STORED_CHARS = 500;
    public static final int MAX_EXTRACT_CHARS = 260;

    public static final String SYSTEM_PROMPT = TASK_MARKER + "你是电商智能客服系统的对话摘要助手。"
            + "请把“已有摘要”和“新增对话”合并压缩为一段不超过 120 字的中文摘要，"
            + "只保留用户身份线索（游客/买家）、咨询过的主要问题、已确认的结论或待办；"
            + "不要编造订单号、金额或承诺，不要输出 Markdown 标题或列表，只输出纯文本摘要。";

    private ConversationSummary() {
    }

    /** 构造发给摘要模型的 user 消息：已有摘要 + 本次新滑出上下文窗口的对话。 */
    public static String buildUserPrompt(String previousSummary, List<AgentMessage> messages) {
        StringBuilder sb = new StringBuilder();
        sb.append("已有摘要：").append(previousSummary == null || previousSummary.isBlank() ? "（无）" : previousSummary.trim()).append("\n\n");
        sb.append("新增对话：\n");
        if (messages != null) {
            for (AgentMessage m : messages) {
                String role = AgentMessage.ROLE_USER.equals(m.getRole()) ? "用户" : "客服";
                sb.append(role).append("：").append(oneLine(m.getContent(), 200)).append('\n');
            }
        }
        return sb.toString().trim();
    }

    /** 清洗模型摘要输出：压缩空白并限制存储长度；空内容返回 null。 */
    public static String sanitize(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.replaceAll("\\s+", " ").trim();
        if (text.isEmpty()) {
            return null;
        }
        return text.length() <= MAX_STORED_CHARS ? text : text.substring(0, MAX_STORED_CHARS);
    }

    /**
     * 提取式兜底摘要：模型摘要失败时，把已有摘要与滑出窗口的用户问题/客服回复首句拼成一段短摘要，
     * 保证上下文预算裁剪后仍保留最基本的早期信息。
     */
    public static String extractiveFallback(String previousSummary, List<AgentMessage> messages) {
        StringBuilder sb = new StringBuilder();
        if (previousSummary != null && !previousSummary.isBlank()) {
            sb.append(previousSummary.trim());
        }
        if (messages != null) {
            for (AgentMessage m : messages) {
                String content = oneLine(m.getContent(), 60);
                if (content.isEmpty()) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append("；");
                }
                sb.append(AgentMessage.ROLE_USER.equals(m.getRole()) ? "用户问过：" : "客服答过：").append(content);
                if (sb.length() >= MAX_EXTRACT_CHARS) {
                    break;
                }
            }
        }
        String text = sb.toString();
        if (text.length() > MAX_EXTRACT_CHARS) {
            text = text.substring(0, MAX_EXTRACT_CHARS) + "…";
        }
        return sanitize(text);
    }

    private static String oneLine(String text, int max) {
        if (text == null) {
            return "";
        }
        String value = text.replaceAll("\\s+", " ").trim();
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }
}
