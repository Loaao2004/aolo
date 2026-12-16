package com.aolo.trade.notification.service;

import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.fund.mapper.FundQueryMapper;
import com.aolo.trade.notification.entity.Notification;
import com.aolo.trade.notification.event.NotificationCreatedEvent;
import com.aolo.trade.notification.mapper.NotificationMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内通知：三端（买家/商家/平台）统一写入与已读管理；dedupe_key 幂等去重。
 */
@Slf4j
@Service
public class NotificationService {

    public static final String RECEIVER_MEMBER = "MEMBER";
    public static final String RECEIVER_MERCHANT = "MERCHANT";
    public static final String RECEIVER_PLATFORM = "PLATFORM";

    private final NotificationMapper notificationMapper;
    private final FundQueryMapper fundQueryMapper;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationService(NotificationMapper notificationMapper, FundQueryMapper fundQueryMapper,
                               ApplicationEventPublisher eventPublisher) {
        this.notificationMapper = notificationMapper;
        this.fundQueryMapper = fundQueryMapper;
        this.eventPublisher = eventPublisher;
    }

    public void notifyMember(Long memberId, String type, String title, String content,
                             String bizType, String bizNo, String dedupeSuffix) {
        create(RECEIVER_MEMBER, memberId, type, title, content, bizType, bizNo, dedupeSuffix);
    }

    public void notifyMerchant(Long merchantId, String type, String title, String content,
                               String bizType, String bizNo, String dedupeSuffix) {
        create(RECEIVER_MERCHANT, merchantId, type, title, content, bizType, bizNo, dedupeSuffix);
    }

    public void notifyPlatform(String type, String title, String content,
                               String bizType, String bizNo, String dedupeSuffix) {
        List<Long> userIds = fundQueryMapper.selectActivePlatformUserIds();
        for (Long userId : userIds) {
            create(RECEIVER_PLATFORM, userId, type, title, content, bizType, bizNo, dedupeSuffix);
        }
    }

    private void create(String receiverType, Long receiverId, String type, String title, String content,
                        String bizType, String bizNo, String dedupeSuffix) {
        if (receiverId == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setReceiverType(receiverType);
        notification.setReceiverId(receiverId);
        notification.setType(type);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setBizType(bizType);
        notification.setBizNo(bizNo);
        notification.setReadFlag(false);
        if (dedupeSuffix != null && !dedupeSuffix.isBlank()) {
            String key = receiverType + ":" + receiverId + ":" + dedupeSuffix;
            notification.setDedupeKey(key.length() > 120 ? key.substring(0, 120) : key);
        }
        notification.setCreateTime(LocalDateTime.now());
        try {
            notificationMapper.insert(notification);
            eventPublisher.publishEvent(new NotificationCreatedEvent(receiverType, receiverId, notification));
        } catch (DuplicateKeyException e) {
            log.debug("通知去重跳过: {}", notification.getDedupeKey());
        }
    }

    public PageResult<Notification> page(String receiverType, Long receiverId, boolean unreadOnly,
                                         PageQuery pageQuery) {
        Page<Notification> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Notification> wrapper = new LambdaQueryWrapper<Notification>()
                .eq(Notification::getReceiverType, receiverType)
                .eq(Notification::getReceiverId, receiverId);
        if (unreadOnly) {
            wrapper.eq(Notification::getReadFlag, false);
        }
        wrapper.orderByDesc(Notification::getCreateTime).orderByDesc(Notification::getId);
        Page<Notification> result = notificationMapper.selectPage(page, wrapper);
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), result.getRecords());
    }

    public long unreadCount(String receiverType, Long receiverId) {
        Long count = notificationMapper.selectCount(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getReceiverType, receiverType)
                .eq(Notification::getReceiverId, receiverId)
                .eq(Notification::getReadFlag, false));
        return count == null ? 0L : count;
    }

    public void markRead(String receiverType, Long receiverId, Long id) {
        notificationMapper.update(null, new LambdaUpdateWrapper<Notification>()
                .eq(Notification::getId, id)
                .eq(Notification::getReceiverType, receiverType)
                .eq(Notification::getReceiverId, receiverId)
                .set(Notification::getReadFlag, true));
    }

    public void readAll(String receiverType, Long receiverId) {
        notificationMapper.update(null, new LambdaUpdateWrapper<Notification>()
                .eq(Notification::getReceiverType, receiverType)
                .eq(Notification::getReceiverId, receiverId)
                .eq(Notification::getReadFlag, false)
                .set(Notification::getReadFlag, true));
    }
}
