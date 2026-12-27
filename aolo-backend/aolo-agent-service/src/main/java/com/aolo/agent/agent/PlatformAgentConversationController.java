package com.aolo.agent.agent;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpLogic;
import com.aolo.agent.auth.PlatformPermissionChecker;
import com.aolo.agent.web.PageResult;
import com.aolo.agent.web.R;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台端智能客服会话监管与人工坐席：查看所有用户会话与提问，接待“用户已要求人工服务”的会话并直接回复。
 */
@RestController
@RequestMapping("/api/platform/agent/conversations")
public class PlatformAgentConversationController {

    private static final String REQUIRED_PERMISSION = "platform:agent:conversation:view";

    private final ChatService chatService;
    private final PlatformPermissionChecker permissionChecker;
    private final StpLogic platformStpLogic;

    public PlatformAgentConversationController(ChatService chatService, PlatformPermissionChecker permissionChecker,
                                               @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.chatService = chatService;
        this.permissionChecker = permissionChecker;
        this.platformStpLogic = platformStpLogic;
    }

    private void requirePermission() {
        Long userId = platformStpLogic.getLoginIdAsLong();
        if (!permissionChecker.hasPermission(userId, REQUIRED_PERMISSION)) {
            throw new NotPermissionException(REQUIRED_PERMISSION, "platform");
        }
    }

    @GetMapping
    public R<PageResult<AgentDtos.PlatformConversationItem>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        requirePermission();
        return R.ok(chatService.listConversations(status, keyword, pageNum, pageSize));
    }

    @GetMapping("/{conversationNo}")
    public R<AgentDtos.PlatformConversationDetail> detail(@PathVariable String conversationNo) {
        requirePermission();
        return R.ok(chatService.getConversationDetail(conversationNo));
    }

    public record HumanAcceptRequest(String operatorName) {
    }

    /** 人工坐席开始接待：待人工会话转为“人工接待中”。 */
    @PostMapping("/{conversationNo}/human/accept")
    public R<AgentDtos.PlatformConversationDetail> acceptHuman(
            @PathVariable String conversationNo,
            @RequestBody(required = false) HumanAcceptRequest request) {
        requirePermission();
        Long operatorId = platformStpLogic.getLoginIdAsLong();
        return R.ok(chatService.acceptHuman(operatorId, request == null ? null : request.operatorName(), conversationNo));
    }

    public record HumanReplyRequest(String content, String operatorName) {
    }

    /** 人工坐席回复：待人工会话自动接入后回复，人工接待中直接回复。 */
    @PostMapping("/{conversationNo}/human/messages")
    public R<AgentDtos.PlatformConversationDetail> replyHuman(
            @PathVariable String conversationNo,
            @RequestBody(required = false) HumanReplyRequest request) {
        requirePermission();
        Long operatorId = platformStpLogic.getLoginIdAsLong();
        return R.ok(chatService.replyAsHuman(operatorId, request == null ? null : request.operatorName(), conversationNo,
                request == null ? null : request.content()));
    }

    public record HumanEndRequest(String operatorName) {
    }

    /** 人工坐席结束接待（或取消待人工）：会话恢复智能客服。 */
    @PostMapping("/{conversationNo}/human/end")
    public R<AgentDtos.PlatformConversationDetail> endHuman(
            @PathVariable String conversationNo,
            @RequestBody(required = false) HumanEndRequest request) {
        requirePermission();
        Long operatorId = platformStpLogic.getLoginIdAsLong();
        return R.ok(chatService.endHuman(operatorId, request == null ? null : request.operatorName(), conversationNo));
    }
}
