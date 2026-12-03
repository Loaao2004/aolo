package com.aolo.trade.order.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台强制关闭子订单参数。
 */
@Data
public class PlatformOrderCloseDTO {

    @Size(max = 255, message = "关闭原因不能超过 255 位")
    private String reason;
}
