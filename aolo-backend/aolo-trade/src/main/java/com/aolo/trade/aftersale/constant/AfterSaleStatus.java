package com.aolo.trade.aftersale.constant;

import java.util.Set;

/**
 * 售后状态与类型常量。
 */
public final class AfterSaleStatus {

    public static final String PENDING_MERCHANT = "PENDING_MERCHANT";
    public static final String WAIT_BUYER_RETURN = "WAIT_BUYER_RETURN";
    public static final String BUYER_RETURNED = "BUYER_RETURNED";
    public static final String MERCHANT_RECEIVED = "MERCHANT_RECEIVED";
    public static final String REFUNDING = "REFUNDING";
    public static final String REFUND_FAILED = "REFUND_FAILED";
    public static final String COMPLETED = "COMPLETED";
    public static final String MERCHANT_REJECTED = "MERCHANT_REJECTED";
    public static final String PLATFORM_PENDING = "PLATFORM_PENDING";
    public static final String PLATFORM_REJECTED = "PLATFORM_REJECTED";
    public static final String CANCELLED = "CANCELLED";

    public static final String TYPE_REFUND_ONLY = "REFUND_ONLY";
    public static final String TYPE_RETURN_REFUND = "RETURN_REFUND";

    /** 平台强制关闭订单时创建的售后单原因标识。 */
    public static final String REASON_PLATFORM_FORCE_CLOSE = "平台强制关闭订单";

    /** 同一子订单不允许同时存在多个进行中的售后。 */
    public static final Set<String> ACTIVE_STATUSES = Set.of(
            PENDING_MERCHANT, WAIT_BUYER_RETURN, BUYER_RETURNED,
            MERCHANT_RECEIVED, REFUNDING, REFUND_FAILED, PLATFORM_PENDING);

    private AfterSaleStatus() {
    }
}
