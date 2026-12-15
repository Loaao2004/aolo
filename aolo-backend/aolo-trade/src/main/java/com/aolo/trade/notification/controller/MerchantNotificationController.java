package com.aolo.trade.notification.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.notification.entity.Notification;
import com.aolo.trade.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家站内通知（按商家共享收件箱）。
 */
@Tag(name = "商家通知")
@RestController
@RequestMapping("/api/merchant/notifications")
public class MerchantNotificationController {

    private final NotificationService notificationService;
    private final MerchantAccessService merchantAccessService;
    private final StpLogic merchantStpLogic;

    public MerchantNotificationController(NotificationService notificationService,
                                          MerchantAccessService merchantAccessService,
                                          @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.notificationService = notificationService;
        this.merchantAccessService = merchantAccessService;
        this.merchantStpLogic = merchantStpLogic;
    }

    private Long merchantId() {
        return merchantAccessService.requireActiveUser(merchantStpLogic.getLoginIdAsLong()).getMerchantId();
    }

    @Operation(summary = "通知列表")
    @GetMapping
    public R<PageResult<Notification>> page(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                            PageQuery pageQuery) {
        return R.ok(notificationService.page(NotificationService.RECEIVER_MERCHANT, merchantId(), unreadOnly, pageQuery));
    }

    @Operation(summary = "未读通知数")
    @GetMapping("/unread-count")
    public R<Long> unreadCount() {
        return R.ok(notificationService.unreadCount(NotificationService.RECEIVER_MERCHANT, merchantId()));
    }

    @Operation(summary = "标记单条已读")
    @PostMapping("/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(NotificationService.RECEIVER_MERCHANT, merchantId(), id);
        return R.ok();
    }

    @Operation(summary = "全部标记已读")
    @PostMapping("/read-all")
    public R<Void> readAll() {
        notificationService.readAll(NotificationService.RECEIVER_MERCHANT, merchantId());
        return R.ok();
    }
}
