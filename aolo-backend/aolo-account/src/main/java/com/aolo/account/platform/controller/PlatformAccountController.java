package com.aolo.account.platform.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.platform.dto.AccountPasswordDTO;
import com.aolo.account.platform.dto.AccountRoleDTO;
import com.aolo.account.platform.dto.AccountStatusDTO;
import com.aolo.account.platform.dto.PlatformAccountCreateDTO;
import com.aolo.account.platform.service.PlatformRbacService;
import com.aolo.account.platform.vo.PlatformAccountVO;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台账号管理接口。
 */
@Tag(name = "平台账号管理")
@RestController
@RequestMapping("/api/platform/accounts")
public class PlatformAccountController {

    private final PlatformRbacService rbacService;
    private final StpLogic platformStpLogic;

    public PlatformAccountController(PlatformRbacService rbacService,
                                     @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.rbacService = rbacService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "平台账号列表")
    @GetMapping
    public R<PageResult<PlatformAccountVO>> page(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status,
                                                 PageQuery pageQuery) {
        platformStpLogic.checkPermission("platform:account:manage");
        return R.ok(rbacService.pageAccounts(keyword, status, pageQuery));
    }

    @Operation(summary = "新增平台账号")
    @PostMapping
    public R<Long> create(@Valid @RequestBody PlatformAccountCreateDTO dto) {
        platformStpLogic.checkPermission("platform:account:manage");
        return R.ok(rbacService.createAccount(dto));
    }

    @Operation(summary = "启用/禁用平台账号")
    @PutMapping("/{id}/status")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody AccountStatusDTO dto) {
        platformStpLogic.checkPermission("platform:account:manage");
        rbacService.updateAccountStatus(platformStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }

    @Operation(summary = "调整平台账号角色")
    @PutMapping("/{id}/role")
    public R<Void> updateRole(@PathVariable Long id, @Valid @RequestBody AccountRoleDTO dto) {
        platformStpLogic.checkPermission("platform:account:manage");
        rbacService.updateAccountRole(platformStpLogic.getLoginIdAsLong(), id, dto.getRoleKey());
        return R.ok();
    }

    @Operation(summary = "重置平台账号密码")
    @PutMapping("/{id}/password")
    public R<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody AccountPasswordDTO dto) {
        platformStpLogic.checkPermission("platform:account:manage");
        rbacService.resetAccountPassword(platformStpLogic.getLoginIdAsLong(), id, dto.getNewPassword());
        return R.ok();
    }
}
