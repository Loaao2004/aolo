package com.aolo.trade.aftersale.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后详情。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AfterSaleDetailVO extends AfterSaleListVO {

    private String description;

    private List<String> images;

    private String returnLogisticsCompany;

    private String returnLogisticsNo;

    private LocalDateTime returnTime;

    private String merchantRemark;

    private LocalDateTime merchantAuditTime;

    private LocalDateTime receiveTime;

    private String platformRemark;

    private LocalDateTime platformAuditTime;

    private LocalDateTime completeTime;

    private LocalDateTime cancelTime;

    private List<AfterSaleItemVO> items;

    private List<AfterSaleLogVO> logs;

    private RefundRecordVO refund;
}
