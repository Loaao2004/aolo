package com.aolo.trade.aftersale.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 买家申请售后。
 */
@Data
public class AfterSaleApplyDTO {

    @NotBlank(message = "子订单号不能为空")
    private String subOrderNo;

    /** REFUND_ONLY / RETURN_REFUND */
    @NotBlank(message = "售后类型不能为空")
    private String type;

    @NotBlank(message = "售后原因不能为空")
    @Size(max = 255, message = "售后原因不能超过 255 位")
    private String reason;

    @Size(max = 1000, message = "问题描述不能超过 1000 位")
    private String description;

    private List<String> images;

    @NotEmpty(message = "请选择售后商品")
    @Valid
    private List<AfterSaleItemDTO> items;
}
