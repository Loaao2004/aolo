package com.aolo.trade.notification.controller;

import cn.dev33.satoken.stp.StpLogic;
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
 * 平台站内通知。
 */
@Tag(name = "平台通知")
@RestController
@RequestMapping("/api/platform/notifications")
public class PlatformNotificationController {

    private final NotificationService notificationService;
    private final StpLogic platformStpLogic;

    public PlatformNotificationController(NotificationService notificationService,
                                          @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.notificationService = notificationService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "通知列表")
    @GetMapping
    public R<PageResult<Notification>> page(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                            PageQuery pageQuery) {
        return R.ok(notificationService.page(NotificationService.RECEIVER_PLATFORM,
                platformStpLogic.getLoginIdAsLong(), unreadOnly, pageQuery));
    }

    @Operation(summary = "未读通知数")
    @GetMapping("/unread-count")
    public R<Long> unreadCount() {
        return R.ok(notificationService.unreadCount(NotificationService.RECEIVER_PLATFORM,
                platformStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "标记单条已读")
    @PostMapping("/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(NotificationService.RECEIVER_PLATFORM,
                platformStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }

    @Operation(summary = "全部标记已读")
    @PostMapping("/read-all")
    public R<Void> readAll() {
        notificationService.readAll(NotificationService.RECEIVER_PLATFORM, platformStpLogic.getLoginIdAsLong());
        return R.ok();
    }
}
