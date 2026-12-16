package com.aolo.notify.push;

import com.aolo.notify.ws.NotificationWebSocketHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 订阅核心单体发布的通知推送事件（Redis Pub/Sub 频道 aolo:notify:push），
 * 转为前端协议帧后由 WebSocket 下发：
 * {"type":"notification","unreadCount":n,"notification":{...同 REST Notification 字段...}}
 * 多个 notify 实例同时订阅同一频道，各自只推给本实例持有的在线会话（多实例水平扩展）。
 */
@Slf4j
@Component
public class NotificationPushSubscriber implements MessageListener {

    public static final String CHANNEL = "aolo:notify:push";

    private final NotificationWebSocketHandler webSocketHandler;
    private final ObjectMapper objectMapper;

    public NotificationPushSubscriber(NotificationWebSocketHandler webSocketHandler, ObjectMapper objectMapper) {
        this.webSocketHandler = webSocketHandler;
        this.objectMapper = objectMapper;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String body = new String(message.getBody(), StandardCharsets.UTF_8);
            JsonNode root = objectMapper.readTree(body);
            String receiverType = root.path("receiverType").asText("");
            JsonNode receiverIdNode = root.get("receiverId");
            JsonNode notification = root.get("notification");
            if (receiverType.isEmpty() || receiverIdNode == null || receiverIdNode.isNull() || notification == null) {
                return;
            }
            ObjectNode frame = objectMapper.createObjectNode();
            frame.put("type", "notification");
            frame.put("unreadCount", root.path("unreadCount").asLong());
            frame.set("notification", notification);
            webSocketHandler.push(receiverType, receiverIdNode.asLong(), objectMapper.writeValueAsString(frame));
        } catch (Exception e) {
            log.warn("处理通知推送事件失败: {}", e.getMessage());
        }
    }
}
