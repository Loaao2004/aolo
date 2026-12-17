package com.aolo.integration.trade;

import com.aolo.integration.account.AccountInternalClient;
import com.aolo.integration.account.dto.AccountStore;
import com.aolo.trade.port.StoreQueryPort;
import com.aolo.trade.port.dto.StoreInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * trade.StoreQueryPort 适配：经账户服务内部 API 查询店铺（Phase 3.3，Redis 短缓存见 AccountInternalClient）。
 */
@Component
public class TradeStoreQueryAdapter implements StoreQueryPort {

    private final AccountInternalClient accountInternalClient;

    public TradeStoreQueryAdapter(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public StoreInfo findStore(Long storeId) {
        return toInfo(accountInternalClient.findStore(storeId));
    }

    @Override
    public Map<Long, StoreInfo> findStores(Collection<Long> storeIds) {
        if (storeIds == null || storeIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AccountStore> stores = accountInternalClient.findStores(storeIds);
        Map<Long, StoreInfo> result = new LinkedHashMap<>();
        for (Map.Entry<Long, AccountStore> entry : stores.entrySet()) {
            result.put(entry.getKey(), toInfo(entry.getValue()));
        }
        return result;
    }

    private static StoreInfo toInfo(AccountStore store) {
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
