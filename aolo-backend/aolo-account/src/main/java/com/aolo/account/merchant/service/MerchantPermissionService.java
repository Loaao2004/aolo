package com.aolo.account.merchant.service;

import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantUserMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 商家子账号接口级权限：按角色返回权限点。
 */
@Service
public class MerchantPermissionService {

    public static final String STORE_MANAGE = "merchant:store:manage";
    public static final String SUB_ACCOUNT_MANAGE = "merchant:sub-account:manage";
    public static final String PRODUCT_WRITE = "merchant:product:write";
    public static final String FILE_UPLOAD = "merchant:file:upload";
    public static final String ORDER_SHIP = "merchant:order:ship";
    public static final String AFTER_SALE_HANDLE = "merchant:after-sale:handle";
    public static final String REVIEW_REPLY = "merchant:review:reply";
    public static final String FINANCE_WITHDRAW = "merchant:finance:withdraw";

    private static final List<String> ADMIN_PERMISSIONS = List.of(
            STORE_MANAGE, SUB_ACCOUNT_MANAGE, PRODUCT_WRITE, FILE_UPLOAD,
            ORDER_SHIP, AFTER_SALE_HANDLE, REVIEW_REPLY, FINANCE_WITHDRAW);

    private static final Map<String, List<String>> ROLE_PERMISSIONS = Map.of(
            "MERCHANT_ADMIN", ADMIN_PERMISSIONS,
            "MERCHANT_MANAGER", List.of(PRODUCT_WRITE, FILE_UPLOAD, ORDER_SHIP, AFTER_SALE_HANDLE, REVIEW_REPLY),
            "MERCHANT_STAFF", List.of(ORDER_SHIP));

    private final MerchantUserMapper merchantUserMapper;

    public MerchantPermissionService(MerchantUserMapper merchantUserMapper) {
        this.merchantUserMapper = merchantUserMapper;
    }

    public List<String> permissionsOf(Long merchantUserId) {
        MerchantUser user = merchantUserMapper.selectById(merchantUserId);
        if (user == null || !"NORMAL".equals(user.getStatus())) {
            return List.of();
        }
        return permissionsOfRole(user.getRoleKey());
    }

    public List<String> rolesOf(Long merchantUserId) {
        MerchantUser user = merchantUserMapper.selectById(merchantUserId);
        if (user == null || !"NORMAL".equals(user.getStatus())) {
            return List.of();
        }
        return ROLE_PERMISSIONS.containsKey(user.getRoleKey()) ? List.of(user.getRoleKey()) : List.of();
    }

    public List<String> permissionsOfRole(String roleKey) {
        return ROLE_PERMISSIONS.getOrDefault(roleKey, List.of());
    }
}
