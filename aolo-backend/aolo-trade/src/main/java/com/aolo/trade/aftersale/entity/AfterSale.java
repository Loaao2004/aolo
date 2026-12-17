package com.aolo.trade.aftersale.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 售后单。
 */
@Data
@TableName("after_sale")
public class AfterSale {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String afterSaleNo;

    private Long mainOrderId;

    private Long subOrderId;

    private String orderNo;

    private String subOrderNo;

    private Long memberId;

    private Long merchantId;

    private Long storeId;

    /** Phase 3.6：店铺名称快照（售后申请时固化，店铺改名不影响历史售后展示）。 */
    private String storeName;

    /** REFUND_ONLY / RETURN_REFUND */
    private String type;

    private String status;

    private String reason;

    private String description;

    /** JSON 数组字符串。 */
    private String images;

    private BigDecimal refundAmount;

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

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
