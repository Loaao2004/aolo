package com.aolo.auth.controller;

import com.aolo.account.merchant.vo.MerchantUserVO;
import com.aolo.auth.dto.MerchantLoginDTO;
import com.aolo.auth.dto.MerchantPasswordDTO;
import com.aolo.auth.service.MerchantAuthService;
import com.aolo.auth.vo.MerchantLoginVO;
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
 * 商家认证接口。
 */
@Tag(name = "商家认证")
@RestController
@RequestMapping("/api/merchant")
public class MerchantAuthController {

    private final MerchantAuthService merchantAuthService;

    public MerchantAuthController(MerchantAuthService merchantAuthService) {
        this.merchantAuthService = merchantAuthService;
    }

    @Operation(summary = "商家登录")
    @PostMapping("/auth/login")
    @com.aolo.common.ratelimit.RateLimit(name = "login", limit = 60, windowSeconds = 60,
            scope = com.aolo.common.ratelimit.RateLimit.Scope.IP)
    public R<MerchantLoginVO> login(@Valid @RequestBody MerchantLoginDTO dto) {
        return R.ok(merchantAuthService.login(dto));
    }

    @Operation(summary = "商家退出登录")
    @PostMapping("/auth/logout")
    public R<Void> logout() {
        merchantAuthService.logout();
        return R.ok();
    }

    @Operation(summary = "商家个人信息")
    @GetMapping("/profile")
    public R<MerchantUserVO> profile() {
        return R.ok(merchantAuthService.profile());
    }

    @Operation(summary = "修改商家密码")
    @PutMapping("/password")
    public R<Void> changePassword(@Valid @RequestBody MerchantPasswordDTO dto) {
        merchantAuthService.changePassword(dto);
        return R.ok();
    }
}
