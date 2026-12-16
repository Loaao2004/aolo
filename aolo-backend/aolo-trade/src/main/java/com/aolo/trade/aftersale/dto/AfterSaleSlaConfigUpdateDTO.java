package com.aolo.trade.aftersale.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 售后 SLA 阈值修改参数。
 */
@Data
public class AfterSaleSlaConfigUpdateDTO {

    @NotNull(message = "预警阈值不能为空")
    @Min(value = 1, message = "预警阈值不能小于 1 小时")
    @Max(value = 720, message = "预警阈值不能大于 720 小时")
    private Integer warnHours;

    @NotNull(message = "超时阈值不能为空")
    @Min(value = 2, message = "超时阈值不能小于 2 小时")
    @Max(value = 720, message = "超时阈值不能大于 720 小时")
    private Integer overdueHours;
}
