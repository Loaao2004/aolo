package com.aolo.account.merchant.service;

import com.aolo.account.merchant.dto.StoreCreateDTO;
import com.aolo.account.merchant.dto.StoreUpdateDTO;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.vo.StoreVO;
import com.aolo.common.cache.CatalogCacheService;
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
    private final MerchantAccessService merchantAccessService;
    private final CatalogCacheService catalogCache;

    public StoreService(StoreMapper storeMapper,
                        MerchantAccessService merchantAccessService,
                        CatalogCacheService catalogCache) {
        this.storeMapper = storeMapper;
        this.merchantAccessService = merchantAccessService;
        this.catalogCache = catalogCache;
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
        catalogCache.evictStoreChanged();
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
        if (dto.getStoreName() == null && dto.getLogo() == null
                && dto.getDescription() == null && dto.getStatus() == null
                && dto.getShippingFee() == null && dto.getFreeShippingThreshold() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "没有需要修改的内容");
        }

        Store update = new Store();
        update.setId(store.getId());
        update.setStoreName(dto.getStoreName());
        update.setLogo(dto.getLogo());
        update.setDescription(dto.getDescription());
        update.setStatus(dto.getStatus());
        update.setShippingFee(dto.getShippingFee());
        update.setFreeShippingThreshold(dto.getFreeShippingThreshold());
        storeMapper.updateById(update);
        catalogCache.evictStoreChanged();
    }

    private MerchantUser getMerchantUser(Long merchantUserId) {
        return merchantAccessService.requireActiveUser(merchantUserId);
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
