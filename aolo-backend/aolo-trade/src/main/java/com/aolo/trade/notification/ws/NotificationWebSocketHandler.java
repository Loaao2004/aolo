package com.aolo.trade.notification.ws;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.trade.notification.entity.Notification;
import com.aolo.trade.notification.service.NotificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 站内通知 WebSocket 通道：/api/ws/notify?token=xxx。
 * 握手时按 Sa-Token 依次校验 member / merchant / platform 三套登录态；
 * 收件箱 key 与通知表一致：MEMBER:{memberId} / MERCHANT:{merchantId} / PLATFORM:{platformUserId}。
 */
@Slf4j
@Component
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    private static final String ATTR_KEY = "aolo.notify.key";
    private static final CloseStatus UNAUTHORIZED = new CloseStatus(4401, "unauthorized");

    private final Map<String, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final StpLogic memberStpLogic;
    private final StpLogic merchantStpLogic;
    private final StpLogic platformStpLogic;
    private final MerchantAccessService merchantAccessService;

    public NotificationWebSocketHandler(ObjectMapper objectMapper,
                                        @Qualifier("memberStpLogic") StpLogic memberStpLogic,
                                        @Qualifier("merchantStpLogic") StpLogic merchantStpLogic,
                                        @Qualifier("platformStpLogic") StpLogic platformStpLogic,
                                        MerchantAccessService merchantAccessService) {
        this.objectMapper = objectMapper;
        this.memberStpLogic = memberStpLogic;
        this.merchantStpLogic = merchantStpLogic;
        this.platformStpLogic = platformStpLogic;
        this.merchantAccessService = merchantAccessService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = resolveToken(session.getUri());
        String key = token == null ? null : resolveKey(token);
        if (key == null) {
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
     * 推送新建通知：{"type":"notification","unreadCount":n,"notification":{...}}。
     */
    public void push(String receiverType, Long receiverId, long unreadCount, Notification notification) {
        if (receiverId == null) {
            return;
        }
        Set<WebSocketSession> targets = sessions.get(key(receiverType, receiverId));
        if (targets == null || targets.isEmpty()) {
            return;
        }
        String json;
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("type", "notification");
            payload.put("unreadCount", unreadCount);
            payload.put("notification", notification);
            json = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.warn("序列化通知推送失败: {}", e.getMessage());
            return;
        }
        for (WebSocketSession session : targets) {
            sendQuietly(session, json);
        }
    }

    private void sendQuietly(WebSocketSession session, String json) {
        try {
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(json));
                }
            }
        } catch (Exception e) {
            log.debug("通知 WebSocket 发送失败，移除会话: {}", e.getMessage());
            removeSession(session);
        }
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
                return key(NotificationService.RECEIVER_MEMBER, Long.valueOf(memberId.toString()));
            }
            Object merchantUserId = merchantStpLogic.getLoginIdByToken(token);
            if (merchantUserId != null) {
                Long userId = Long.valueOf(merchantUserId.toString());
                Long merchantId = merchantAccessService.requireActiveUser(userId).getMerchantId();
                return merchantId == null ? null : key(NotificationService.RECEIVER_MERCHANT, merchantId);
            }
            Object platformUserId = platformStpLogic.getLoginIdByToken(token);
            if (platformUserId != null) {
                return key(NotificationService.RECEIVER_PLATFORM, Long.valueOf(platformUserId.toString()));
            }
        } catch (Exception e) {
            log.debug("通知 WebSocket 鉴权失败: {}", e.getMessage());
        }
        return null;
    }

    private static String key(String receiverType, Long receiverId) {
        return receiverType + ":" + receiverId;
    }
}
