package com.aolo.trade.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 购物车结算参数。
 */
@Data
public class OrderCreateDTO {

    @NotBlank(message = "requestId 不能为空")
    @Size(max = 64, message = "requestId 不能超过 64 位")
    private String requestId;

    private Long addressId;

    /** 使用的会员优惠券ID。 */
    private Long memberCouponId;

    @Size(max = 255, message = "备注不能超过 255 位")
    private String remark;
}
