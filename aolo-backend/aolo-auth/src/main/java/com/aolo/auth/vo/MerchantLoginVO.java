package com.aolo.auth.vo;

import com.aolo.account.merchant.vo.MerchantUserVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 商家登录结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MerchantLoginVO {

    private String token;

    private MerchantUserVO merchantUser;

    private Long merchantId;

    private String roleKey;

    private boolean hasStore;
}
