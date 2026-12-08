package com.aolo.account.merchant.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.dto.SubAccountCreateDTO;
import com.aolo.account.merchant.dto.SubAccountPasswordDTO;
import com.aolo.account.merchant.dto.SubAccountStatusDTO;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.account.merchant.service.MerchantSubAccountService;
import com.aolo.account.merchant.vo.MerchantRoleVO;
import com.aolo.account.merchant.vo.MerchantUserVO;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 商家角色与子账号接口。
 */
@Tag(name = "商家子账号")
@RestController
@RequestMapping("/api/merchant")
public class MerchantSubAccountController {

    private final MerchantSubAccountService merchantSubAccountService;
    private final StpLogic merchantStpLogic;

    public MerchantSubAccountController(MerchantSubAccountService merchantSubAccountService,
                                        @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.merchantSubAccountService = merchantSubAccountService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "商家预设角色")
    @GetMapping("/roles")
    public R<List<MerchantRoleVO>> roles() {
        return R.ok(merchantSubAccountService.roles());
    }

    @Operation(summary = "子账号列表")
    @GetMapping("/sub-accounts")
    public R<PageResult<MerchantUserVO>> page(PageQuery pageQuery) {
        merchantStpLogic.checkPermission(MerchantPermissionService.SUB_ACCOUNT_MANAGE);
        return R.ok(merchantSubAccountService.page(
                merchantStpLogic.getLoginIdAsLong(), pageQuery));
    }

    @Operation(summary = "创建子账号")
    @PostMapping("/sub-accounts")
    public R<Long> create(@Valid @RequestBody SubAccountCreateDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.SUB_ACCOUNT_MANAGE);
        return R.ok(merchantSubAccountService.create(
                merchantStpLogic.getLoginIdAsLong(), dto));
    }

    @Operation(summary = "启用/禁用子账号")
    @PutMapping("/sub-accounts/{id}/status")
    public R<Void> updateStatus(@PathVariable Long id,
                                @Valid @RequestBody SubAccountStatusDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.SUB_ACCOUNT_MANAGE);
        merchantSubAccountService.updateStatus(
                merchantStpLogic.getLoginIdAsLong(), id, dto.getStatus());
        return R.ok();
    }

    @Operation(summary = "重置子账号密码")
    @PutMapping("/sub-accounts/{id}/reset-password")
    public R<Void> resetPassword(@PathVariable Long id,
                                 @Valid @RequestBody SubAccountPasswordDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.SUB_ACCOUNT_MANAGE);
        merchantSubAccountService.resetPassword(
                merchantStpLogic.getLoginIdAsLong(), id, dto.getNewPassword());
        return R.ok();
    }
}
