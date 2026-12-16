package com.aolo.notify.notification;

import cn.dev33.satoken.exception.NotPermissionException;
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
 * 平台站内通知（方案 B 第二期：通知域 REST 由 notify 服务提供）。
 * 权限口径与单体 ApiPermissionService 一致：/api/platform/notifications/** 需 platform:dashboard:view。
 */
@RestController
@RequestMapping("/api/platform/notifications")
public class PlatformNotificationController {

    private static final String REQUIRED_PERMISSION = "platform:dashboard:view";

    private final NotificationQueryService notificationQueryService;
    private final PlatformPermissionChecker platformPermissionChecker;
    private final StpLogic platformStpLogic;

    public PlatformNotificationController(NotificationQueryService notificationQueryService,
                                          PlatformPermissionChecker platformPermissionChecker,
                                          @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.notificationQueryService = notificationQueryService;
        this.platformPermissionChecker = platformPermissionChecker;
        this.platformStpLogic = platformStpLogic;
    }

    private Long userId() {
        Long userId = platformStpLogic.getLoginIdAsLong();
        if (!platformPermissionChecker.hasPermission(userId, REQUIRED_PERMISSION)) {
            throw new NotPermissionException(REQUIRED_PERMISSION, "platform");
        }
        return userId;
    }

    @GetMapping
    public R<PageResult<NotificationView>> page(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                PageQuery pageQuery) {
        return R.ok(notificationQueryService.page(NotificationQueryService.RECEIVER_PLATFORM,
                userId(), unreadOnly, pageQuery));
    }

    @GetMapping("/unread-count")
    public R<Long> unreadCount() {
        return R.ok(notificationQueryService.unreadCount(NotificationQueryService.RECEIVER_PLATFORM, userId()));
    }

    @PostMapping("/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        notificationQueryService.markRead(NotificationQueryService.RECEIVER_PLATFORM, userId(), id);
        return R.ok();
    }

    @PostMapping("/read-all")
    public R<Void> readAll() {
        notificationQueryService.readAll(NotificationQueryService.RECEIVER_PLATFORM, userId());
        return R.ok();
    }
}
