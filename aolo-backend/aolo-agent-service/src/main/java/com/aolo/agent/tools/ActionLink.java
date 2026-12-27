package com.aolo.agent.tools;

/**
 * 客服回答附带的站内跳转按钮（前端通过 router.push 跳转）。
 */
public record ActionLink(String label, String url) {
}
