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
 * 买家站内通知（方案 B 第二期：通知域 REST 由 notify 服务提供，对外路径/参数/响应不变）。
 */
@RestController
@RequestMapping("/api/member/notifications")
public class MemberNotificationController {

    private final NotificationQueryService notificationQueryService;
    private final StpLogic memberStpLogic;

    public MemberNotificationController(NotificationQueryService notificationQueryService,
                                        @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.notificationQueryService = notificationQueryService;
        this.memberStpLogic = memberStpLogic;
    }

    @GetMapping
    public R<PageResult<NotificationView>> page(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                PageQuery pageQuery) {
        return R.ok(notificationQueryService.page(NotificationQueryService.RECEIVER_MEMBER,
                memberStpLogic.getLoginIdAsLong(), unreadOnly, pageQuery));
    }

    @GetMapping("/unread-count")
    public R<Long> unreadCount() {
        return R.ok(notificationQueryService.unreadCount(NotificationQueryService.RECEIVER_MEMBER,
                memberStpLogic.getLoginIdAsLong()));
    }

    @PostMapping("/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        notificationQueryService.markRead(NotificationQueryService.RECEIVER_MEMBER,
                memberStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }

    @PostMapping("/read-all")
    public R<Void> readAll() {
        notificationQueryService.readAll(NotificationQueryService.RECEIVER_MEMBER,
                memberStpLogic.getLoginIdAsLong());
        return R.ok();
    }
}
