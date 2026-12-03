package com.aolo.account.merchant.service;

import com.aolo.account.merchant.dto.StoreCreateDTO;
import com.aolo.account.merchant.dto.StoreUpdateDTO;
import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.MerchantUserMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.vo.StoreVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * 店铺服务。
 */
@Service
public class StoreService {

    private static final Set<String> STATUS_SET = Set.of("OPEN", "CLOSED");

    private final StoreMapper storeMapper;
    private final MerchantUserMapper merchantUserMapper;
    private final MerchantMapper merchantMapper;

    public StoreService(StoreMapper storeMapper,
                        MerchantUserMapper merchantUserMapper,
                        MerchantMapper merchantMapper) {
        this.storeMapper = storeMapper;
        this.merchantUserMapper = merchantUserMapper;
        this.merchantMapper = merchantMapper;
    }

    public StoreVO getStore(Long merchantUserId) {
        MerchantUser user = getMerchantUser(merchantUserId);
        Store store = getByMerchantId(user.getMerchantId());
        return StoreVO.from(store);
    }

    @Transactional
    public StoreVO create(Long merchantUserId, StoreCreateDTO dto) {
        MerchantUser user = getMerchantUser(merchantUserId);
        requireAdmin(user);

        Long count = storeMapper.selectCount(new LambdaQueryWrapper<Store>()
                .eq(Store::getMerchantId, user.getMerchantId()));
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.CONFLICT, "当前商家已创建店铺");
        }

        Store store = new Store();
        store.setMerchantId(user.getMerchantId());
        store.setStoreName(dto.getStoreName());
        store.setLogo(dto.getLogo() == null ? "" : dto.getLogo());
        store.setDescription(dto.getDescription() == null ? "" : dto.getDescription());
        store.setStatus("OPEN");
        storeMapper.insert(store);
        return StoreVO.from(store);
    }

    @Transactional
    public void update(Long merchantUserId, StoreUpdateDTO dto) {
        MerchantUser user = getMerchantUser(merchantUserId);
        requireAdmin(user);

        Store store = getByMerchantId(user.getMerchantId());
        if (store == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "店铺不存在");
        }
        if (dto.getStatus() != null && !STATUS_SET.contains(dto.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺状态不合法");
        }

        Store update = new Store();
        update.setId(store.getId());
        update.setStoreName(dto.getStoreName());
        update.setLogo(dto.getLogo());
        update.setDescription(dto.getDescription());
        update.setStatus(dto.getStatus());
        storeMapper.updateById(update);
    }

    private MerchantUser getMerchantUser(Long merchantUserId) {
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

    private Store getByMerchantId(Long merchantId) {
        return storeMapper.selectOne(new LambdaQueryWrapper<Store>()
                .eq(Store::getMerchantId, merchantId)
                .last("LIMIT 1"));
    }

    private void requireAdmin(MerchantUser user) {
        if (!"MERCHANT_ADMIN".equals(user.getRoleKey())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有商家管理员可以操作店铺");
        }
    }
}
