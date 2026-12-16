package com.aolo.integration.trade;

import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.trade.port.StoreQueryPort;
import com.aolo.trade.port.dto.StoreInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * trade.StoreQueryPort 的本地适配：委托 account 域 StoreMapper。
 */
@Component
public class TradeStoreQueryAdapter implements StoreQueryPort {

    private final StoreMapper storeMapper;

    public TradeStoreQueryAdapter(StoreMapper storeMapper) {
        this.storeMapper = storeMapper;
    }

    @Override
    public StoreInfo findStore(Long storeId) {
        return toInfo(storeMapper.selectById(storeId));
    }

    @Override
    public Map<Long, StoreInfo> findStores(Collection<Long> storeIds) {
        if (storeIds == null || storeIds.isEmpty()) {
            return Map.of();
        }
        return storeMapper.selectBatchIds(storeIds).stream()
                .collect(Collectors.toMap(Store::getId, TradeStoreQueryAdapter::toInfo, (a, b) -> a));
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
