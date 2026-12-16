package com.aolo.trade.aftersale.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后列表项。
 */
@Data
public class AfterSaleListVO {

    private String afterSaleNo;

    private String orderNo;

    private String subOrderNo;

    private String type;

    private String status;

    private String reason;

    private BigDecimal refundAmount;

    private Long memberId;

    private Long merchantId;

    private Long storeId;

    private String storeName;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 最新状态时间（取 update_time，缺省回退 create_time）。 */
    private LocalDateTime latestStatusTime;

    /** 商家处理时间。 */
    private LocalDateTime merchantAuditTime;

    /** 平台仲裁时间。 */
    private LocalDateTime platformAuditTime;

    /** 售后商品摘要。 */
    private List<AfterSaleItemVO> items;

    /** 售后商品总件数（数量求和）。 */
    private Integer itemCount;

    /** SLA：待处理/待裁决状态下的等待小时数（保留 1 位小数），其他状态为 null。 */
    private Double pendingHours;

    /** SLA 等级：NORMAL / WARN（≥预警阈值，默认 24h）/ OVERDUE（≥超时阈值，默认 48h），阈值见 after_sale_sla_config。 */
    private String slaLevel;
}
