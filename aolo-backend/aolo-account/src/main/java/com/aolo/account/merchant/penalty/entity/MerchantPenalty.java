package com.aolo.account.merchant.penalty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商家违规处罚。
 */
@Data
@TableName("merchant_penalty")
public class MerchantPenalty {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long merchantId;

    private String penaltyType;

    private String reason;

    private String status;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private Long operatorId;

    private String operatorName;

    private LocalDateTime revokeTime;

    private Long revokedBy;

    private String revokeReason;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
