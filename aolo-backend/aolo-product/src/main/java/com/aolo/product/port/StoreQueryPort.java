package com.aolo.product.port;

import com.aolo.product.port.dto.StoreInfo;

import java.util.List;

/**
 * 商品域查询账户域店铺的端口。
 */
public interface StoreQueryPort {

    /**
     * 按店铺 ID 查询，不存在返回 null。
     */
    StoreInfo findStore(Long storeId);

    /**
     * 按商家 ID 查询店铺（一个商家一个店铺，取第一条），不存在返回 null。
     */
    StoreInfo findStoreByMerchantId(Long merchantId);

    /**
     * 查询全部「营业中且商家审核通过」的店铺（保持原查询顺序）。
     */
    List<StoreInfo> listOpenApprovedStores();

    /**
     * 按关键词搜索「营业中且商家审核通过」的店铺，按创建时间倒序取前 limit 条。
     */
    List<StoreInfo> searchOpenApprovedStores(String keyword, int limit);
}
