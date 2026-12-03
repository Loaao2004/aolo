package com.aolo.account.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商家账号，包括商家管理员、经理、员工。
 */
@Data
@TableName("merchant_user")
public class MerchantUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long merchantId;

    private String username;

    private String password;

    private String roleKey;

    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
