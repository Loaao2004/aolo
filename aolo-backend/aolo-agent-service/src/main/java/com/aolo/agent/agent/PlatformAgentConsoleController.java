package com.aolo.agent.agent;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpLogic;
import com.aolo.agent.auth.PlatformPermissionChecker;
import com.aolo.agent.web.R;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台端智能客服控制台接口：Agent 运行总览、知识库文档/分块查看与检索测试（只读）。
 */
@RestController
@RequestMapping("/api/platform/agent")
public class PlatformAgentConsoleController {

    private static final String PERM_OVERVIEW = "platform:agent:overview:view";
    private static final String PERM_KB = "platform:agent:kb:view";

    private final AgentConsoleService consoleService;
    private final PlatformPermissionChecker permissionChecker;
    private final StpLogic platformStpLogic;

    public PlatformAgentConsoleController(AgentConsoleService consoleService, PlatformPermissionChecker permissionChecker,
                                          @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.consoleService = consoleService;
        this.permissionChecker = permissionChecker;
        this.platformStpLogic = platformStpLogic;
    }

    private void requirePermission(String permission) {
        Long userId = platformStpLogic.getLoginIdAsLong();
        if (!permissionChecker.hasPermission(userId, permission)) {
            throw new NotPermissionException(permission, "platform");
        }
    }

    @GetMapping("/overview")
    public R<AgentConsoleDtos.Overview> overview() {
        requirePermission(PERM_OVERVIEW);
        return R.ok(consoleService.overview());
    }

    @GetMapping("/kb/documents")
    public R<AgentConsoleDtos.KbDocumentList> kbDocuments() {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbDocuments());
    }

    @GetMapping("/kb/documents/{id}/chunks")
    public R<List<AgentConsoleDtos.KbChunkView>> kbChunks(@PathVariable long id) {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbChunks(id));
    }

    public record KbSearchRequest(String query) {
    }

    @PostMapping("/kb/search")
    public R<AgentConsoleDtos.KbSearchResult> kbSearch(@RequestBody(required = false) KbSearchRequest request) {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbSearch(request == null ? null : request.query()));
    }
}
