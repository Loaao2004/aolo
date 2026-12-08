package com.aolo.account.platform.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.platform.dto.RoleMenuDTO;
import com.aolo.account.platform.dto.RoleSaveDTO;
import com.aolo.account.platform.service.PlatformRbacService;
import com.aolo.account.platform.vo.PlatformMenuVO;
import com.aolo.account.platform.vo.PlatformRoleVO;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台角色与菜单权限接口。
 */
@Tag(name = "平台角色权限")
@RestController
@RequestMapping("/api/platform/rbac")
public class PlatformRbacController {

    private final PlatformRbacService rbacService;
    private final StpLogic platformStpLogic;

    public PlatformRbacController(PlatformRbacService rbacService,
                                  @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.rbacService = rbacService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "当前账号的菜单")
    @GetMapping("/menus/mine")
    public R<List<PlatformMenuVO>> myMenus() {
        return R.ok(rbacService.menusOf(platformStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "全部菜单")
    @GetMapping("/menus")
    public R<List<PlatformMenuVO>> menus() {
        platformStpLogic.checkPermission("platform:role:manage");
        return R.ok(rbacService.allMenus());
    }

    @Operation(summary = "角色列表")
    @GetMapping("/roles")
    public R<List<PlatformRoleVO>> roles() {
        platformStpLogic.checkPermission("platform:role:manage");
        return R.ok(rbacService.listRoles());
    }

    @Operation(summary = "新增角色")
    @PostMapping("/roles")
    public R<Long> createRole(@Valid @RequestBody RoleSaveDTO dto) {
        platformStpLogic.checkPermission("platform:role:manage");
        return R.ok(rbacService.createRole(dto));
    }

    @Operation(summary = "修改角色")
    @PutMapping("/roles/{id}")
    public R<Void> updateRole(@PathVariable Long id, @Valid @RequestBody RoleSaveDTO dto) {
        platformStpLogic.checkPermission("platform:role:manage");
        rbacService.updateRole(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除角色")
    @DeleteMapping("/roles/{id}")
    public R<Void> deleteRole(@PathVariable Long id) {
        platformStpLogic.checkPermission("platform:role:manage");
        rbacService.deleteRole(id);
        return R.ok();
    }

    @Operation(summary = "角色已授权菜单")
    @GetMapping("/roles/{id}/menus")
    public R<List<Long>> roleMenus(@PathVariable Long id) {
        platformStpLogic.checkPermission("platform:role:manage");
        return R.ok(rbacService.roleMenuIds(id));
    }

    @Operation(summary = "保存角色菜单授权")
    @PutMapping("/roles/{id}/menus")
    public R<Void> assignMenus(@PathVariable Long id, @Valid @RequestBody RoleMenuDTO dto) {
        platformStpLogic.checkPermission("platform:role:manage");
        rbacService.assignMenus(id, dto.getMenuIds());
        return R.ok();
    }
}
