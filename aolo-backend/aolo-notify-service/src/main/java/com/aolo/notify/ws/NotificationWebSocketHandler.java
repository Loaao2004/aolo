package com.aolo.notify.ws;

import cn.dev33.satoken.stp.StpLogic;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 站内通知 WebSocket 通道：/api/ws/notify?token=xxx（对外 URL 与拆分前一致，由边缘网关/Nginx 路由到本服务）。
 * 握手时按 Sa-Token 依次校验 member / merchant / platform 三套登录态；
 * 收件箱 key 与通知表一致：MEMBER:{memberId} / MERCHANT:{merchantId} / PLATFORM:{platformUserId}。
 */
@Slf4j
@Component
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    public static final String RECEIVER_MEMBER = "MEMBER";
    public static final String RECEIVER_MERCHANT = "MERCHANT";
    public static final String RECEIVER_PLATFORM = "PLATFORM";

    private static final String ATTR_KEY = "aolo.notify.key";
    private static final CloseStatus UNAUTHORIZED = new CloseStatus(4401, "unauthorized");

    private final Map<String, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();
    private final StpLogic memberStpLogic;
    private final StpLogic merchantStpLogic;
    private final StpLogic platformStpLogic;
    private final JdbcTemplate jdbcTemplate;
    private final Counter pushFramesCounter;
    private final Counter pushOfflineCounter;
    private final Counter handshakeRejectedCounter;

    public NotificationWebSocketHandler(@Qualifier("memberStpLogic") StpLogic memberStpLogic,
                                        @Qualifier("merchantStpLogic") StpLogic merchantStpLogic,
                                        @Qualifier("platformStpLogic") StpLogic platformStpLogic,
                                        JdbcTemplate jdbcTemplate,
                                        MeterRegistry meterRegistry) {
        this.memberStpLogic = memberStpLogic;
        this.merchantStpLogic = merchantStpLogic;
        this.platformStpLogic = platformStpLogic;
        this.jdbcTemplate = jdbcTemplate;
        // Prometheus 指标（/actuator/prometheus）：在线收件箱数、在线会话数、成功下发帧数、本实例无会话的推送事件数、鉴权失败拒绝数
        Gauge.builder("aolo.ws.connections", this, NotificationWebSocketHandler::onlineKeyCount)
                .description("当前实例在线收件箱数（按 member/merchant/platform + id 去重）")
                .register(meterRegistry);
        Gauge.builder("aolo.ws.sessions", this, NotificationWebSocketHandler::onlineSessionCount)
                .description("当前实例在线 WebSocket 会话数")
                .register(meterRegistry);
        this.pushFramesCounter = Counter.builder("aolo.ws.push.frames")
                .description("通知 WebSocket 帧成功下发数")
                .register(meterRegistry);
        this.pushOfflineCounter = Counter.builder("aolo.ws.push.offline")
                .description("推送事件命中本实例但无在线会话的次数")
                .register(meterRegistry);
        this.handshakeRejectedCounter = Counter.builder("aolo.ws.handshake.rejected")
                .description("WebSocket 握手鉴权失败（4401）次数")
                .register(meterRegistry);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = resolveToken(session.getUri());
        String key = token == null ? null : resolveKey(token);
        if (key == null) {
            handshakeRejectedCounter.increment();
            session.close(UNAUTHORIZED);
            return;
        }
        session.getAttributes().put(ATTR_KEY, key);
        sessions.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(session);
        log.debug("通知 WebSocket 已连接: {}", key);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        if (payload != null && payload.contains("ping")) {
            sendQuietly(session, "{\"type\":\"pong\"}");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        removeSession(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("通知 WebSocket 传输异常: {}", exception.getMessage());
        removeSession(session);
    }

    /**
     * 推送已序列化好的 WS 帧到某收件箱在本实例上的全部在线会话。
     */
    public void push(String receiverType, Long receiverId, String frameJson) {
        if (receiverId == null) {
            return;
        }
        Set<WebSocketSession> targets = sessions.get(key(receiverType, receiverId));
        if (targets == null || targets.isEmpty()) {
            pushOfflineCounter.increment();
            return;
        }
        for (WebSocketSession session : targets) {
            if (sendQuietly(session, frameJson)) {
                pushFramesCounter.increment();
            }
        }
    }

    /** 当前实例在线收件箱数（按收件箱 key 计数），供指标/排查用。 */
    public int onlineKeyCount() {
        return sessions.size();
    }

    /** 当前实例在线会话数（同一收件箱可多端/多标签页连接）。 */
    public int onlineSessionCount() {
        int count = 0;
        for (Set<WebSocketSession> set : sessions.values()) {
            count += set.size();
        }
        return count;
    }

    private boolean sendQuietly(WebSocketSession session, String json) {
        try {
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(json));
                    return true;
                }
            }
        } catch (Exception e) {
            log.debug("通知 WebSocket 发送失败，移除会话: {}", e.getMessage());
            removeSession(session);
        }
        return false;
    }

    private void removeSession(WebSocketSession session) {
        Object key = session.getAttributes().get(ATTR_KEY);
        if (key == null) {
            return;
        }
        Set<WebSocketSession> set = sessions.get(key.toString());
        if (set != null) {
            set.remove(session);
            if (set.isEmpty()) {
                sessions.remove(key.toString(), set);
            }
        }
    }

    private String resolveToken(URI uri) {
        if (uri == null || uri.getRawQuery() == null) {
            return null;
        }
        for (String pair : uri.getRawQuery().split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0 && "token".equals(pair.substring(0, idx))) {
                String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                return value.isBlank() ? null : value;
            }
        }
        return null;
    }

    private String resolveKey(String token) {
        try {
            Object memberId = memberStpLogic.getLoginIdByToken(token);
            if (memberId != null) {
                return key(RECEIVER_MEMBER, Long.valueOf(memberId.toString()));
            }
            Object merchantUserId = merchantStpLogic.getLoginIdByToken(token);
            if (merchantUserId != null) {
                Long merchantId = activeMerchantId(Long.valueOf(merchantUserId.toString()));
                return merchantId == null ? null : key(RECEIVER_MERCHANT, merchantId);
            }
            Object platformUserId = platformStpLogic.getLoginIdByToken(token);
            if (platformUserId != null) {
                return key(RECEIVER_PLATFORM, Long.valueOf(platformUserId.toString()));
            }
        } catch (Exception e) {
            log.debug("通知 WebSocket 鉴权失败: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 商家账号须为 NORMAL 且商家主体 APPROVED（与单体 MerchantAccessService.requireActive 口径一致），
     * 按 merchantId 归到商家共享收件箱。
     */
    private Long activeMerchantId(Long merchantUserId) {
        List<Long> ids = jdbcTemplate.query(
                "SELECT u.merchant_id FROM merchant_user u JOIN merchant m ON m.id = u.merchant_id "
                        + "WHERE u.id = ? AND u.status = 'NORMAL' AND m.status = 'APPROVED' AND m.deleted = 0",
                (rs, rowNum) -> rs.getLong(1), merchantUserId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static String key(String receiverType, Long receiverId) {
        return receiverType + ":" + receiverId;
    }
}
