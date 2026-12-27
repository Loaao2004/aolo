package com.aolo.agent.agent;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpLogic;
import com.aolo.agent.auth.PlatformPermissionChecker;
import com.aolo.agent.web.R;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台端智能客服控制台接口：Agent 运行总览、知识库查看/在线编辑/重建索引/检索测试与 RAG 评测。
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

    @GetMapping("/overview/trend")
    public R<AgentConsoleDtos.Trend> trend(@RequestParam(value = "days", defaultValue = "7") int days) {
        requirePermission(PERM_OVERVIEW);
        return R.ok(consoleService.trend(days));
    }

    @GetMapping("/kb/documents")
    public R<AgentConsoleDtos.KbDocumentList> kbDocuments() {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbDocuments());
    }

    @GetMapping("/kb/documents/{id}")
    public R<AgentConsoleDtos.KbDocumentDetail> kbDocument(@PathVariable long id) {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbDocument(id));
    }

    @GetMapping("/kb/documents/{id}/chunks")
    public R<List<AgentConsoleDtos.KbChunkView>> kbChunks(@PathVariable long id) {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbChunks(id));
    }

    public record KbDocumentRequest(String title, String category, String content) {
    }

    @PostMapping("/kb/documents")
    public R<AgentConsoleDtos.KbDocumentDetail> kbCreate(@RequestBody(required = false) KbDocumentRequest request) {
        requirePermission(PERM_KB);
        KbDocumentRequest req = request == null ? new KbDocumentRequest(null, null, null) : request;
        return R.ok(consoleService.kbCreate(req.title(), req.category(), req.content()));
    }

    @PutMapping("/kb/documents/{id}")
    public R<AgentConsoleDtos.KbDocumentDetail> kbUpdate(@PathVariable long id,
                                                         @RequestBody(required = false) KbDocumentRequest request) {
        requirePermission(PERM_KB);
        KbDocumentRequest req = request == null ? new KbDocumentRequest(null, null, null) : request;
        return R.ok(consoleService.kbUpdate(id, req.title(), req.category(), req.content()));
    }

    @PostMapping("/kb/documents/{id}/reset")
    public R<AgentConsoleDtos.KbDocumentDetail> kbReset(@PathVariable long id) {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbReset(id));
    }

    @DeleteMapping("/kb/documents/{id}")
    public R<Void> kbDelete(@PathVariable long id) {
        requirePermission(PERM_KB);
        consoleService.kbDelete(id);
        return R.ok();
    }

    @PostMapping("/kb/reindex")
    public R<AgentConsoleDtos.KbReindexResult> kbReindex() {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbReindex());
    }

    @GetMapping("/kb/eval")
    public R<AgentConsoleDtos.KbEvalResult> kbEval() {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbEval());
    }

    public record KbSearchRequest(String query) {
    }

    @PostMapping("/kb/search")
    public R<AgentConsoleDtos.KbSearchResult> kbSearch(@RequestBody(required = false) KbSearchRequest request) {
        requirePermission(PERM_KB);
        return R.ok(consoleService.kbSearch(request == null ? null : request.query()));
    }
}
