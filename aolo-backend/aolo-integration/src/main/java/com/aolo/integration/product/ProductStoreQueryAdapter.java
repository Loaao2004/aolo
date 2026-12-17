package com.aolo.integration.product;

import com.aolo.integration.account.AccountInternalClient;
import com.aolo.integration.account.dto.AccountStore;
import com.aolo.product.port.StoreQueryPort;
import com.aolo.product.port.dto.StoreInfo;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * product.StoreQueryPort 适配：经账户服务内部 API 查询店铺（Phase 3.3，Redis 短缓存见 AccountInternalClient）。
 */
@Component
public class ProductStoreQueryAdapter implements StoreQueryPort {

    private final AccountInternalClient accountInternalClient;

    public ProductStoreQueryAdapter(AccountInternalClient accountInternalClient) {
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
        return accountInternalClient.listOpenApprovedStores().stream()
                .map(ProductStoreQueryAdapter::toInfo)
                .toList();
    }

    @Override
    public List<StoreInfo> searchOpenApprovedStores(String keyword, int limit) {
        return accountInternalClient.searchOpenApprovedStores(keyword, limit).stream()
                .map(ProductStoreQueryAdapter::toInfo)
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
