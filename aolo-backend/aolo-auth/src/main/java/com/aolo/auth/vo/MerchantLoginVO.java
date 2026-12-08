package com.aolo.auth.vo;

import com.aolo.account.merchant.vo.MerchantUserVO;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 商家登录结果。
 */
@Data
@NoArgsConstructor
public class MerchantLoginVO {

    private String token;

    private MerchantUserVO merchantUser;

    private Long merchantId;

    private String roleKey;

    private boolean hasStore;

    private List<String> permissions;
}
