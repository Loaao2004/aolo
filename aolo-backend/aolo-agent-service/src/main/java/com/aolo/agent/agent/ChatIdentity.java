package com.aolo.agent.agent;

import com.aolo.agent.tools.ToolContext;

/**
 * 调用方身份：登录买家（buyerId + 原始 Token）或游客（guestId）。
 */
public record ChatIdentity(Long buyerId, String memberToken, String guestId) {

    public boolean isMember() {
        return buyerId != null;
    }

    public String rateKey() {
        return buyerId != null ? "m:" + buyerId : "g:" + guestId;
    }

    public ToolContext toolContext() {
        return new ToolContext(buyerId, memberToken, guestId);
    }
}
