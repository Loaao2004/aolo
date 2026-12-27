package com.aolo.agent.tools;

/**
 * 工具调用身份上下文：登录买家携带 buyerId 与原始 Bearer Token（用于调业务接口）；游客仅 guestId。
 */
public record ToolContext(Long buyerId, String memberToken, String guestId) {

    public boolean isMember() {
        return buyerId != null && memberToken != null && !memberToken.isBlank();
    }
}
