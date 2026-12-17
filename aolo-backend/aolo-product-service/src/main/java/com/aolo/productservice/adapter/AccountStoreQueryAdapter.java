package com.aolo.productservice.adapter;

import com.aolo.client.account.AccountInternalClient;
import com.aolo.client.account.dto.AccountStore;
import com.aolo.product.port.StoreQueryPort;
import com.aolo.product.port.dto.StoreInfo;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 商品域 StoreQueryPort 适配：经账户服务内部 API 查询店铺（Phase 3.3 / 3.4，Redis 5s 短缓存见 AccountInternalClient）。
 */
@Component
public class AccountStoreQueryAdapter implements StoreQueryPort {

    private final AccountInternalClient accountInternalClient;

    public AccountStoreQueryAdapter(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public StoreInfo findStore(Long storeId) {
        return toInfo(accountInternalClient.findStore(storeId));
    }

    @Override
    public StoreInfo findStoreByMerchantId(Long merchantId) {
        return toInfo(accountInternalClient.findStoreByMerchantId(merchantId));
    }

    @Override
    public List<StoreInfo> listOpenApprovedStores() {
        return accountInternalClient.listOpenApprovedStores().stream().map(AccountStoreQueryAdapter::toInfo).toList();
    }

    @Override
    public List<StoreInfo> searchOpenApprovedStores(String keyword, int limit) {
        return accountInternalClient.searchOpenApprovedStores(keyword, limit).stream()
                .map(AccountStoreQueryAdapter::toInfo)
                .toList();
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
