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
        return user;
    }
}
