package com.aolo.account.merchant.vo;

import com.aolo.account.merchant.entity.Store;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 店铺返回对象。
 */
@Data
public class StoreVO {

    private Long id;
    private Long merchantId;
    private String storeName;
    private String logo;
    private String description;
    private String status;
    private BigDecimal shippingFee;
    private BigDecimal freeShippingThreshold;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static StoreVO from(Store store) {
        if (store == null) {
            return null;
        }
        StoreVO vo = new StoreVO();
        vo.setId(store.getId());
        vo.setMerchantId(store.getMerchantId());
        vo.setStoreName(store.getStoreName());
        vo.setLogo(store.getLogo());
        vo.setDescription(store.getDescription());
        vo.setStatus(store.getStatus());
        vo.setShippingFee(store.getShippingFee());
        vo.setFreeShippingThreshold(store.getFreeShippingThreshold());
        vo.setCreateTime(store.getCreateTime());
        vo.setUpdateTime(store.getUpdateTime());
        return vo;
    }
}
