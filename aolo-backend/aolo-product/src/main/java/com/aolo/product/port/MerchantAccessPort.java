package com.aolo.product.port;

import com.aolo.product.port.dto.MerchantInfo;
import com.aolo.product.port.dto.MerchantUserInfo;

/**
 * 商品域访问账户域（商家）的端口。
 * 本地单体由 aolo-integration 中的适配器实现；后续可替换为 account-service 内部 API。
 */
public interface MerchantAccessPort {

    /**
     * 校验商家账号与商家主体都处于可用状态，返回商家账号信息。
     */
    MerchantUserInfo requireActiveUser(Long merchantUserId);

    /**
     * 按 merchantId 判断商家主体是否可售（APPROVED）。
     */
    boolean isApprovedMerchant(Long merchantId);

    /**
     * 查询商家主体信息，不存在返回 null。
     */
    MerchantInfo findMerchant(Long merchantId);
}
