package com.aolo.account.merchant.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 商家预设角色。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MerchantRoleVO {

    private String roleKey;
    private String roleName;
}
