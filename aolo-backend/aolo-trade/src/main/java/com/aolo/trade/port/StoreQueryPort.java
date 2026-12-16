package com.aolo.trade.port;

import com.aolo.trade.port.dto.StoreInfo;

import java.util.Collection;
import java.util.Map;

/**
 * 交易域查询店铺信息的端口。
 */
public interface StoreQueryPort {

    /**
     * 按店铺 ID 查询，不存在返回 null。
     */
    StoreInfo findStore(Long storeId);

    /**
     * 批量查询店铺（storeId -> StoreInfo）。
     */
    Map<Long, StoreInfo> findStores(Collection<Long> storeIds);
}
