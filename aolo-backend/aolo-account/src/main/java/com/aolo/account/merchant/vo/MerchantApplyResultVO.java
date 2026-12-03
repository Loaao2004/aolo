package com.aolo.account.merchant.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 商家入驻申请提交结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MerchantApplyResultVO {

    private String applyNo;

    private String status;
}
