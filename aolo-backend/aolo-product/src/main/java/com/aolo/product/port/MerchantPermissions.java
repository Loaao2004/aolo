package com.aolo.product.port;

/**
 * 商家子账号接口权限点（与账户域 permission key 保持一致，经 Sa-Token 权限校验）。
 */
public final class MerchantPermissions {

    public static final String PRODUCT_WRITE = "merchant:product:write";
    public static final String FILE_UPLOAD = "merchant:file:upload";

    private MerchantPermissions() {
    }
}
