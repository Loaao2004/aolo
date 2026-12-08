package com.aolo.account.platform.audit.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.platform.audit.service.AuditHistoryService;
import com.aolo.account.platform.audit.vo.AuditHistoryVO;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台审核历史接口。
 */
@Tag(name = "平台审核历史")
@RestController
@RequestMapping("/api/platform/audit-history")
public class PlatformAuditHistoryController {

    private final AuditHistoryService auditHistoryService;
    private final StpLogic platformStpLogic;

    public PlatformAuditHistoryController(AuditHistoryService auditHistoryService,
                                          @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.auditHistoryService = auditHistoryService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "审核历史列表")
    @GetMapping
    public R<PageResult<AuditHistoryVO>> page(@RequestParam(required = false) String bizType,
                                              @RequestParam(required = false) String action,
                                              @RequestParam(required = false) String keyword,
                                              PageQuery pageQuery) {
        platformStpLogic.checkPermission("platform:audit-history:view");
        return R.ok(auditHistoryService.page(bizType, action, keyword, pageQuery));
    }
}
