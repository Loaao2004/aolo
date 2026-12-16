package com.aolo.integration.product;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.product.port.StoreQueryPort;
import com.aolo.product.port.dto.StoreInfo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * product.StoreQueryPort 的本地适配：委托 account 域 StoreMapper / MerchantMapper。
 */
@Component
public class ProductStoreQueryAdapter implements StoreQueryPort {

    private final StoreMapper storeMapper;
    private final MerchantMapper merchantMapper;

    public ProductStoreQueryAdapter(StoreMapper storeMapper, MerchantMapper merchantMapper) {
        this.storeMapper = storeMapper;
        this.merchantMapper = merchantMapper;
    }

    @Override
    public StoreInfo findStore(Long storeId) {
        return toInfo(storeMapper.selectById(storeId));
    }

    @Override
    public StoreInfo findStoreByMerchantId(Long merchantId) {
        Store store = storeMapper.selectOne(new LambdaQueryWrapper<Store>()
                .eq(Store::getMerchantId, merchantId)
                .last("LIMIT 1"));
        return toInfo(store);
    }

    @Override
    public List<StoreInfo> listOpenApprovedStores() {
        List<Store> stores = storeMapper.selectList(new LambdaQueryWrapper<Store>()
                .eq(Store::getStatus, "OPEN"));
        if (stores.isEmpty()) {
            return List.of();
        }
        List<Long> merchantIds = stores.stream().map(Store::getMerchantId).distinct().toList();
        Set<Long> approvedIds = merchantMapper.selectList(new LambdaQueryWrapper<Merchant>()
                        .in(Merchant::getId, merchantIds)
                        .eq(Merchant::getStatus, "APPROVED"))
                .stream()
                .map(Merchant::getId)
                .collect(Collectors.toSet());
        return stores.stream()
                .filter(store -> approvedIds.contains(store.getMerchantId()))
                .map(ProductStoreQueryAdapter::toInfo)
                .toList();
    }

    @Override
    public List<StoreInfo> searchOpenApprovedStores(String keyword, int limit) {
        List<Long> approvedMerchantIds = merchantMapper.selectList(new LambdaQueryWrapper<Merchant>()
                        .select(Merchant::getId)
                        .eq(Merchant::getStatus, "APPROVED"))
                .stream()
                .map(Merchant::getId)
                .toList();
        if (approvedMerchantIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<Store> wrapper = new LambdaQueryWrapper<Store>()
                .eq(Store::getStatus, "OPEN")
                .in(Store::getMerchantId, approvedMerchantIds);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(Store::getStoreName, keyword);
        }
        wrapper.orderByDesc(Store::getCreateTime).last("LIMIT " + limit);
        return storeMapper.selectList(wrapper).stream()
                .map(ProductStoreQueryAdapter::toInfo)
                .toList();
    }

    private static StoreInfo toInfo(Store store) {
        if (store == null) {
            return null;
        }
        StoreInfo info = new StoreInfo();
        info.setId(store.getId());
        info.setMerchantId(store.getMerchantId());
        info.setStoreName(store.getStoreName());
        info.setLogo(store.getLogo());
        info.setDescription(store.getDescription());
        info.setStatus(store.getStatus());
        info.setShippingFee(store.getShippingFee());
        info.setFreeShippingThreshold(store.getFreeShippingThreshold());
        info.setCreateTime(store.getCreateTime());
        info.setUpdateTime(store.getUpdateTime());
        return info;
    }
}
