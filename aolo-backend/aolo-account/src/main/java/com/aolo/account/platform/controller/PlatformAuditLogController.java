package com.aolo.account.platform.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.platform.service.PlatformAuditService;
import com.aolo.account.platform.vo.PlatformAuditLogVO;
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
 * 平台操作审计日志接口。
 */
@Tag(name = "平台审计日志")
@RestController
@RequestMapping("/api/platform/audit-logs")
public class PlatformAuditLogController {

    private final PlatformAuditService auditService;
    private final StpLogic platformStpLogic;

    public PlatformAuditLogController(PlatformAuditService auditService,
                                      @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.auditService = auditService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "审计日志列表")
    @GetMapping
    public R<PageResult<PlatformAuditLogVO>> page(@RequestParam(required = false) String keyword,
                                                  PageQuery pageQuery) {
        platformStpLogic.checkPermission("platform:audit:view");
        return R.ok(auditService.page(keyword, pageQuery));
    }
}
