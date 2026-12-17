package com.aolo.notify.notification;

import com.aolo.notify.web.PageQuery;
import com.aolo.notify.web.PageResult;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 通知查询与已读管理（方案 B 第二期：通知域 REST 由 notify 服务接管，与 WS 推送同属一个服务）。
 * Phase 3.2 起经独立数据源 notifyJdbcTemplate 读写通知域 schema aolo_notify 的 notification 表（不再读共享业务库）；分页/排序/口径与原单体 NotificationService 保持一致：
 * 列表按 create_time DESC, id DESC；unreadOnly 仅未读；已读/全部已读都以 receiver_type + receiver_id 限定，避免越权改他人通知。
 */
@Service
public class NotificationQueryService {

    public static final String RECEIVER_MEMBER = "MEMBER";
    public static final String RECEIVER_MERCHANT = "MERCHANT";
    public static final String RECEIVER_PLATFORM = "PLATFORM";

    private static final String COLUMNS =
            "id, receiver_type, receiver_id, type, title, content, biz_type, biz_no, read_flag, dedupe_key, create_time";

    private final JdbcTemplate jdbcTemplate;

    public NotificationQueryService(@Qualifier("notifyJdbcTemplate") JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PageResult<NotificationView> page(String receiverType, Long receiverId, boolean unreadOnly,
                                             PageQuery pageQuery) {
        int pageNum = pageQuery.getPageNum();
        int pageSize = pageQuery.getPageSize();
        String where = " WHERE receiver_type = ? AND receiver_id = ?" + (unreadOnly ? " AND read_flag = 0" : "");
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notification" + where, Long.class,
                receiverType, receiverId);
        long offset = (long) (pageNum - 1) * pageSize;
        List<NotificationView> list = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM notification" + where
                        + " ORDER BY create_time DESC, id DESC LIMIT ? OFFSET ?",
                this::mapRow, receiverType, receiverId, pageSize, offset);
        return PageResult.of(pageNum, pageSize, total == null ? 0L : total, list);
    }

    public long unreadCount(String receiverType, Long receiverId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE receiver_type = ? AND receiver_id = ? AND read_flag = 0",
                Long.class, receiverType, receiverId);
        return count == null ? 0L : count;
    }

    public void markRead(String receiverType, Long receiverId, Long id) {
        jdbcTemplate.update(
                "UPDATE notification SET read_flag = 1 WHERE id = ? AND receiver_type = ? AND receiver_id = ?",
                id, receiverType, receiverId);
    }

    public void readAll(String receiverType, Long receiverId) {
        jdbcTemplate.update(
                "UPDATE notification SET read_flag = 1 WHERE receiver_type = ? AND receiver_id = ? AND read_flag = 0",
                receiverType, receiverId);
    }

    private NotificationView mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new NotificationView(
                rs.getLong("id"),
                rs.getString("receiver_type"),
                rs.getLong("receiver_id"),
                rs.getString("type"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getString("biz_type"),
                rs.getString("biz_no"),
                rs.getBoolean("read_flag"),
                rs.getString("dedupe_key"),
                rs.getObject("create_time", LocalDateTime.class));
    }
}
