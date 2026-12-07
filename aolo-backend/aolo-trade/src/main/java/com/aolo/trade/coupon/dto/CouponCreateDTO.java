package com.aolo.trade.coupon.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 平台创建/修改优惠券。
 */
@Data
public class CouponCreateDTO {

    @NotBlank(message = "优惠券名称不能为空")
    @Size(max = 100, message = "优惠券名称不能超过 100 位")
    private String name;

    @NotNull(message = "使用门槛不能为空")
    @DecimalMin(value = "0.01", message = "使用门槛必须大于 0")
    private BigDecimal thresholdAmount;

    @NotNull(message = "优惠金额不能为空")
    @DecimalMin(value = "0.01", message = "优惠金额必须大于 0")
    private BigDecimal discountAmount;

    @NotNull(message = "发放数量不能为空")
    @Min(value = 1, message = "发放数量必须大于 0")
    private Integer totalQuantity;

    @NotNull(message = "每人限领不能为空")
    @Min(value = 1, message = "每人限领必须大于 0")
    private Integer perMemberLimit;

    @NotNull(message = "生效时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "失效时间不能为空")
    private LocalDateTime endTime;

    @Size(max = 500, message = "说明不能超过 500 位")
    private String description;
}
