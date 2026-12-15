package com.aolo.trade.notification.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知。
 */
@Data
@TableName("notification")
public class Notification {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** MEMBER / MERCHANT / PLATFORM */
    private String receiverType;

    private Long receiverId;

    private String type;

    private String title;

    private String content;

    private String bizType;

    private String bizNo;

    private Boolean readFlag;

    private String dedupeKey;

    private LocalDateTime createTime;
}
