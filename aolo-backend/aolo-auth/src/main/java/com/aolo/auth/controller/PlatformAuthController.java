package com.aolo.auth.controller;

import com.aolo.account.platform.vo.PlatformUserVO;
import com.aolo.auth.dto.PlatformLoginDTO;
import com.aolo.auth.dto.PlatformPasswordDTO;
import com.aolo.auth.service.PlatformAuthService;
import com.aolo.auth.vo.PlatformLoginVO;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台员工认证接口。
 */
@Tag(name = "平台认证")
@RestController
@RequestMapping("/api/platform")
public class PlatformAuthController {

    private final PlatformAuthService platformAuthService;

    public PlatformAuthController(PlatformAuthService platformAuthService) {
        this.platformAuthService = platformAuthService;
    }

    @Operation(summary = "平台登录")
    @PostMapping("/auth/login")
    @com.aolo.common.ratelimit.RateLimit(name = "login", limit = 60, windowSeconds = 60,
            scope = com.aolo.common.ratelimit.RateLimit.Scope.IP)
    public R<PlatformLoginVO> login(@Valid @RequestBody PlatformLoginDTO dto) {
        return R.ok(platformAuthService.login(dto));
    }

    @Operation(summary = "平台退出登录")
    @PostMapping("/auth/logout")
    public R<Void> logout() {
        platformAuthService.logout();
        return R.ok();
    }

    @Operation(summary = "平台个人信息")
    @GetMapping("/profile")
    public R<PlatformUserVO> profile() {
        return R.ok(platformAuthService.profile());
    }

    @Operation(summary = "修改平台密码")
    @PutMapping("/password")
    public R<Void> changePassword(@Valid @RequestBody PlatformPasswordDTO dto) {
        platformAuthService.changePassword(dto);
        return R.ok();
    }
}
