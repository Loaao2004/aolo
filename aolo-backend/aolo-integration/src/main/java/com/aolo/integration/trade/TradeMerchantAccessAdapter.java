package com.aolo.integration.trade;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.trade.port.MerchantAccessPort;
import com.aolo.trade.port.dto.MerchantUserInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * trade.MerchantAccessPort 的本地适配：委托 account 域 MerchantAccessService / MerchantMapper。
 */
@Component
public class TradeMerchantAccessAdapter implements MerchantAccessPort {

    private final MerchantAccessService merchantAccessService;
    private final MerchantMapper merchantMapper;

    public TradeMerchantAccessAdapter(MerchantAccessService merchantAccessService,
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
    public String merchantName(Long merchantId) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        return merchant == null ? null : merchant.getMerchantName();
    }

    @Override
    public Map<Long, String> merchantNames(Collection<Long> merchantIds) {
        if (merchantIds == null || merchantIds.isEmpty()) {
            return Map.of();
        }
        return merchantMapper.selectBatchIds(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getMerchantName, (a, b) -> a));
    }
}
