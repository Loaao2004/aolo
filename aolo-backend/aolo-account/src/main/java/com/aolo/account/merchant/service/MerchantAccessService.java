package com.aolo.account.merchant.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.MerchantUserMapper;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import org.springframework.stereotype.Service;

/**
 * 商家访问状态校验。
 */
@Service
public class MerchantAccessService {

    private final MerchantUserMapper merchantUserMapper;
    private final MerchantMapper merchantMapper;

    public MerchantAccessService(MerchantUserMapper merchantUserMapper,
                                 MerchantMapper merchantMapper) {
        this.merchantUserMapper = merchantUserMapper;
        this.merchantMapper = merchantMapper;
    }

    /**
     * 校验商家账号与商家主体都处于可用状态。
     */
    public MerchantUser requireActiveUser(Long merchantUserId) {
        return requireActive(merchantUserId).user();
    }

    /**
     * 按 merchantId 判断商家主体是否可售（商品、店铺、订单链路使用）。
     */
    public boolean isApprovedMerchant(Long merchantId) {
        return isApproved(merchantMapper.selectById(merchantId));
    }

    public boolean isApproved(Merchant merchant) {
        return merchant != null && "APPROVED".equals(merchant.getStatus());
    }

    public MerchantAccess requireActive(Long merchantUserId) {
        MerchantUser user = merchantUserMapper.selectById(merchantUserId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!"NORMAL".equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家账号已被禁用");
        }
        Merchant merchant = merchantMapper.selectById(user.getMerchantId());
        if (merchant == null || !"APPROVED".equals(merchant.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家已被禁用");
        }
        return new MerchantAccess(user, merchant);
    }

    /**
     * 商家账号与主体的组合，避免调用方重复查询。
     */
    public record MerchantAccess(MerchantUser user, Merchant merchant) {
    }
}
