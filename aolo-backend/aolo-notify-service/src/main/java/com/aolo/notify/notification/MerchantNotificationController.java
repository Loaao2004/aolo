package com.aolo.notify.notification;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.notify.web.PageQuery;
import com.aolo.notify.web.PageResult;
import com.aolo.notify.web.R;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家站内通知（按商家共享收件箱；方案 B 第二期：通知域 REST 由 notify 服务提供）。
 */
@RestController
@RequestMapping("/api/merchant/notifications")
public class MerchantNotificationController {

    private final NotificationQueryService notificationQueryService;
    private final MerchantAccessGuard merchantAccessGuard;
    private final StpLogic merchantStpLogic;

    public MerchantNotificationController(NotificationQueryService notificationQueryService,
                                          MerchantAccessGuard merchantAccessGuard,
                                          @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.notificationQueryService = notificationQueryService;
        this.merchantAccessGuard = merchantAccessGuard;
        this.merchantStpLogic = merchantStpLogic;
    }

    private Long merchantId() {
        return merchantAccessGuard.requireActiveMerchantId(merchantStpLogic.getLoginIdAsLong());
    }

    @GetMapping
    public R<PageResult<NotificationView>> page(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                PageQuery pageQuery) {
        return R.ok(notificationQueryService.page(NotificationQueryService.RECEIVER_MERCHANT,
                merchantId(), unreadOnly, pageQuery));
    }

    @GetMapping("/unread-count")
    public R<Long> unreadCount() {
        return R.ok(notificationQueryService.unreadCount(NotificationQueryService.RECEIVER_MERCHANT, merchantId()));
    }

    @PostMapping("/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        notificationQueryService.markRead(NotificationQueryService.RECEIVER_MERCHANT, merchantId(), id);
        return R.ok();
    }

    @PostMapping("/read-all")
    public R<Void> readAll() {
        notificationQueryService.readAll(NotificationQueryService.RECEIVER_MERCHANT, merchantId());
        return R.ok();
    }
}
