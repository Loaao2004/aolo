package com.aolo.trade.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 主订单。
 */
@Data
@TableName("order_main")
public class OrderMain {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private String requestId;

    private Long memberId;

    private BigDecimal totalAmount;

    private BigDecimal shippingFee;

    private BigDecimal payAmount;

    private Long memberCouponId;

    private BigDecimal discountAmount;

    private String status;

    private LocalDateTime payTime;

    private LocalDateTime closeTime;

    private String cancelReason;

    private String receiverName;

    private String receiverPhone;

    private String receiverProvince;

    private String receiverCity;

    private String receiverDistrict;

    private String receiverDetail;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
