package com.aolo.product.port;

/**
 * 商品域写入账户域平台审核历史的端口。
 */
public interface PlatformAuthorityPort {

    /**
     * 记录一条平台审核历史（商品审核/强制下架等）。
     */
    void recordAudit(String bizType, Long bizId, Long merchantId, String bizNo, String bizName,
                     String action, String remark, Long operatorId);
}
