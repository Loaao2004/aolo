package com.aolo.trade.order.service;

import com.aolo.account.merchant.entity.Store;

import java.math.BigDecimal;

/**
 * 运费计算：每商家固定运费 + 满额包邮。
 */
public final class FreightCalculator {

    private FreightCalculator() {
    }

    /**
     * @param store       店铺（含运费配置）
     * @param goodsAmount 该店铺商品金额（不含运费）
     * @return 应收运费
     */
    public static BigDecimal calculate(Store store, BigDecimal goodsAmount) {
        if (store == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal fee = store.getShippingFee() == null ? BigDecimal.ZERO : store.getShippingFee();
        if (fee.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal threshold = store.getFreeShippingThreshold();
        if (threshold != null && threshold.signum() > 0
                && goodsAmount != null && goodsAmount.compareTo(threshold) >= 0) {
            return BigDecimal.ZERO;
        }
        return fee;
    }
}
