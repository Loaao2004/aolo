package com.aolo.account.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商家入驻申请。
 */
@Data
@TableName("merchant_apply")
public class MerchantApply {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String applyNo;

    private String merchantName;

    private String contactName;

    private String contactPhone;

    private String username;

    private String password;

    private String licenseNo;

    private String licenseImage;

    private String status;

    private String auditRemark;

    private LocalDateTime auditTime;

    private Long reviewerId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
