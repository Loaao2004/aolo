package com.aolo.trade.port;

/**
 * 商家子账号接口权限点（与账户域 permission key 保持一致，经 Sa-Token 权限校验）。
 */
public final class MerchantPermissions {

    public static final String ORDER_SHIP = "merchant:order:ship";
    public static final String AFTER_SALE_HANDLE = "merchant:after-sale:handle";
    public static final String REVIEW_REPLY = "merchant:review:reply";

    private MerchantPermissions() {
    }
}
