package com.aolo.auth.controller;

import com.aolo.account.member.vo.MemberVO;
import com.aolo.auth.dto.MemberLoginDTO;
import com.aolo.auth.dto.MemberPasswordDTO;
import com.aolo.auth.dto.MemberRegisterDTO;
import com.aolo.auth.dto.MemberUpdateDTO;
import com.aolo.auth.service.MemberAuthService;
import com.aolo.auth.vo.MemberLoginVO;
import com.aolo.auth.vo.MemberRegisterVO;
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
 * 买家认证接口。
 */
@Tag(name = "买家认证")
@RestController
@RequestMapping("/api/member")
public class MemberAuthController {

    private final MemberAuthService memberAuthService;

    public MemberAuthController(MemberAuthService memberAuthService) {
        this.memberAuthService = memberAuthService;
    }

    @Operation(summary = "买家注册")
    @PostMapping("/auth/register")
    public R<MemberRegisterVO> register(@Valid @RequestBody MemberRegisterDTO dto) {
        return R.ok(new MemberRegisterVO(memberAuthService.register(dto)));
    }

    @Operation(summary = "买家登录")
    @PostMapping("/auth/login")
    @com.aolo.common.ratelimit.RateLimit(name = "login", limit = 60, windowSeconds = 60,
            scope = com.aolo.common.ratelimit.RateLimit.Scope.IP)
    public R<MemberLoginVO> login(@Valid @RequestBody MemberLoginDTO dto) {
        return R.ok(memberAuthService.login(dto));
    }

    @Operation(summary = "买家退出登录")
    @PostMapping("/auth/logout")
    public R<Void> logout() {
        memberAuthService.logout();
        return R.ok();
    }

    @Operation(summary = "买家个人信息")
    @GetMapping("/profile")
    public R<MemberVO> profile() {
        return R.ok(memberAuthService.profile());
    }

    @Operation(summary = "修改买家资料")
    @PutMapping("/profile")
    public R<Void> updateProfile(@Valid @RequestBody MemberUpdateDTO dto) {
        memberAuthService.updateProfile(dto);
        return R.ok();
    }

    @Operation(summary = "修改买家密码")
    @PutMapping("/password")
    public R<Void> changePassword(@Valid @RequestBody MemberPasswordDTO dto) {
        memberAuthService.changePassword(dto);
        return R.ok();
    }
}
