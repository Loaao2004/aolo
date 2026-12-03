package com.aolo.trade.commission.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 佣金记录返回对象。
 */
@Data
public class CommissionRecordVO {

    private Long id;
    private Long orderSubId;
    private String orderSubNo;
    private Long merchantId;
    private Long storeId;
    private String storeName;
    private BigDecimal orderAmount;
    private BigDecimal rate;
    private BigDecimal commissionAmount;
    private String status;
    private LocalDateTime settleTime;
    private LocalDateTime createTime;
}
