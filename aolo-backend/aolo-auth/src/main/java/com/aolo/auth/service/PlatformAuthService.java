package com.aolo.auth.service;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.platform.entity.PlatformUser;
import com.aolo.account.platform.mapper.PlatformUserMapper;
import com.aolo.account.platform.service.PlatformRbacService;
import com.aolo.account.platform.vo.PlatformUserVO;
import com.aolo.auth.dto.PlatformLoginDTO;
import com.aolo.auth.dto.PlatformPasswordDTO;
import com.aolo.auth.vo.PlatformLoginVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 平台账号认证服务。
 */
@Service
public class PlatformAuthService {

    private final PlatformUserMapper platformUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final StpLogic platformStpLogic;
    private final PlatformRbacService platformRbacService;

    public PlatformAuthService(PlatformUserMapper platformUserMapper,
                               PasswordEncoder passwordEncoder,
                               @Qualifier("platformStpLogic") StpLogic platformStpLogic,
                               PlatformRbacService platformRbacService) {
        this.platformUserMapper = platformUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.platformStpLogic = platformStpLogic;
        this.platformRbacService = platformRbacService;
    }

    public PlatformLoginVO login(PlatformLoginDTO dto) {
        PlatformUser user = platformUserMapper.selectOne(new LambdaQueryWrapper<PlatformUser>()
                .eq(PlatformUser::getUsername, dto.getUsername()));
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!"NORMAL".equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }

        platformStpLogic.login(user.getId());
        PlatformLoginVO vo = new PlatformLoginVO();
        vo.setToken(platformStpLogic.getTokenValue());
        vo.setPlatformUser(userVO(user));
        vo.setPermissions(platformRbacService.permissionsOf(user.getId()));
        vo.setMenus(platformRbacService.menusOf(user.getId()));
        return vo;
    }

    public void logout() {
        platformStpLogic.logout();
    }

    public PlatformUserVO profile() {
        Long userId = platformStpLogic.getLoginIdAsLong();
        PlatformUser user = platformUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return userVO(user);
    }

    private PlatformUserVO userVO(PlatformUser user) {
        PlatformUserVO vo = PlatformUserVO.from(user);
        if (vo != null) {
            vo.setRoleName(platformRbacService.roleNameOf(user.getRoleKey()));
        }
        return vo;
    }

    @Transactional
    public void changePassword(PlatformPasswordDTO dto) {
        Long userId = platformStpLogic.getLoginIdAsLong();
        PlatformUser user = platformUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "原密码错误");
        }

        PlatformUser update = new PlatformUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        platformUserMapper.updateById(update);
        // 改密后注销全部旧会话，避免泄露的旧 Token 继续可用
        platformStpLogic.logout(userId);
    }
}
