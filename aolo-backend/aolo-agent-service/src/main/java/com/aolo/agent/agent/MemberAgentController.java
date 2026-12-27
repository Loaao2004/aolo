package com.aolo.agent.agent;

import com.aolo.agent.web.R;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 买家端 / 游客智能客服接口（经网关 /api/agent/** 转发；网关层放行，由本服务解析可选买家 Token 与游客标识）。
 */
@RestController
@RequestMapping("/api/agent")
public class MemberAgentController {

    private final ChatService chatService;
    private final IdentityResolver identityResolver;
    private final ObjectMapper objectMapper;

    public MemberAgentController(ChatService chatService, IdentityResolver identityResolver, ObjectMapper objectMapper) {
        this.chatService = chatService;
        this.identityResolver = identityResolver;
        this.objectMapper = objectMapper;
    }

    public record MessageRequest(String content) {
    }

    @PostMapping("/conversations")
    public R<AgentDtos.ConversationView> create(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        return R.ok(chatService.createConversation(identity));
    }

    /** 当前买家 / 游客自己的历史会话列表（按最近更新倒序）。 */
    @GetMapping("/conversations")
    public R<List<AgentDtos.MemberConversationItem>> list(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId,
            @RequestParam(value = "limit", defaultValue = "20") int limit) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        return R.ok(chatService.listMyConversations(identity, limit));
    }

    @GetMapping("/conversations/{conversationNo}/messages")
    public R<AgentDtos.MemberHistory> history(
            @PathVariable String conversationNo,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        return R.ok(chatService.getHistory(identity, conversationNo));
    }

    /** 增量轮询：返回会话最新状态与 afterId 之后的新消息（人工接待期间接收人工客服回复与状态变化）。 */
    @GetMapping("/conversations/{conversationNo}/updates")
    public R<AgentDtos.MemberUpdates> updates(
            @PathVariable String conversationNo,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId,
            @RequestParam(value = "afterId", defaultValue = "0") long afterId) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        return R.ok(chatService.memberUpdates(identity, conversationNo, afterId));
    }

    /**
     * 发送消息，响应为 text/event-stream（start / tool / delta / action / done / error）。
     * 首次 SSE 事件写出前发生业务错误时抛出异常，由全局异常处理按 {code,msg,data} JSON 返回。
     */
    @PostMapping("/conversations/{conversationNo}/messages")
    public void send(
            @PathVariable String conversationNo,
            @RequestBody(required = false) MessageRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId,
            @RequestHeader(value = "X-Real-IP", required = false) String realIp,
            @RequestHeader(value = "X-Forwarded-For", required = false) String forwardedFor,
            HttpServletRequest servletRequest,
            HttpServletResponse response) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        String content = request == null ? "" : request.content();
        String ip = resolveIp(realIp, forwardedFor, servletRequest);
        ResponseSseSink sink = new ResponseSseSink(response, objectMapper);
        chatService.streamChat(identity, conversationNo, content, ip, sink);
    }

    @PostMapping("/conversations/{conversationNo}/handoff")
    public R<AgentDtos.ConversationView> handoff(
            @PathVariable String conversationNo,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        return R.ok(chatService.handoff(identity, conversationNo));
    }

    @PostMapping("/conversations/{conversationNo}/resume")
    public R<AgentDtos.ConversationView> resume(
            @PathVariable String conversationNo,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        return R.ok(chatService.resume(identity, conversationNo));
    }

    public record FeedbackRequest(Integer value, String reason) {
    }

    /**
     * 对某条智能客服回答点赞（1）/ 点踩（-1）/ 取消（0）；点踩时可附带原因 reason。
     */
    @PostMapping("/conversations/{conversationNo}/messages/{messageId}/feedback")
    public R<AgentDtos.FeedbackView> feedback(
            @PathVariable String conversationNo,
            @PathVariable long messageId,
            @RequestBody(required = false) FeedbackRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Guest-Id", required = false) String guestId) {
        ChatIdentity identity = identityResolver.resolve(authorization, guestId);
        return R.ok(chatService.giveFeedback(identity, conversationNo, messageId,
                request == null ? null : request.value(), request == null ? null : request.reason()));
    }

    private static String resolveIp(String realIp, String forwardedFor, HttpServletRequest request) {
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String first = forwardedFor.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        return request.getRemoteAddr();
    }
}
