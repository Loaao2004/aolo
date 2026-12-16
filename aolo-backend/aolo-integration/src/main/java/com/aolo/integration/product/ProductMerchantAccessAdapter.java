package com.aolo.integration.product;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.product.port.MerchantAccessPort;
import com.aolo.product.port.dto.MerchantInfo;
import com.aolo.product.port.dto.MerchantUserInfo;
import org.springframework.stereotype.Component;

/**
 * product.MerchantAccessPort 的本地适配：委托 account 域 MerchantAccessService / MerchantMapper。
 */
@Component
public class ProductMerchantAccessAdapter implements MerchantAccessPort {

    private final MerchantAccessService merchantAccessService;
    private final MerchantMapper merchantMapper;

    public ProductMerchantAccessAdapter(MerchantAccessService merchantAccessService,
                                        MerchantMapper merchantMapper) {
        this.merchantAccessService = merchantAccessService;
        this.merchantMapper = merchantMapper;
    }

    @Override
    public MerchantUserInfo requireActiveUser(Long merchantUserId) {
        MerchantUser user = merchantAccessService.requireActiveUser(merchantUserId);
        MerchantUserInfo info = new MerchantUserInfo();
        info.setId(user.getId());
        info.setMerchantId(user.getMerchantId());
        info.setUsername(user.getUsername());
        info.setRoleKey(user.getRoleKey());
        info.setStatus(user.getStatus());
        return info;
    }

    @Override
    public boolean isApprovedMerchant(Long merchantId) {
        return merchantAccessService.isApprovedMerchant(merchantId);
    }

    @Override
    public MerchantInfo findMerchant(Long merchantId) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            return null;
        }
        MerchantInfo info = new MerchantInfo();
        info.setId(merchant.getId());
        info.setMerchantName(merchant.getMerchantName());
        info.setStatus(merchant.getStatus());
        return info;
    }
}
