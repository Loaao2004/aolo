package com.aolo.account.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 买家收货地址。
 */
@Data
@TableName("member_address")
public class MemberAddress {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long memberId;

    @TableField("receiver")
    private String receiverName;

    @TableField("phone")
    private String receiverPhone;

    private String province;

    private String city;

    private String district;

    @TableField("detail")
    private String detailAddress;

    private Boolean isDefault;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
