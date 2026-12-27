package com.aolo.agent.agent;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpLogic;
import com.aolo.agent.auth.PlatformPermissionChecker;
import com.aolo.agent.web.PageResult;
import com.aolo.agent.web.R;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台端智能客服会话监管（只读）：查看所有用户会话与提问，待人工会话带“用户已要求人工服务”标记。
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
}
