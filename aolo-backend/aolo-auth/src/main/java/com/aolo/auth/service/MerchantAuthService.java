package com.aolo.auth.service;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.MerchantUserMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.account.merchant.vo.MerchantUserVO;
import com.aolo.auth.dto.MerchantLoginDTO;
import com.aolo.auth.dto.MerchantPasswordDTO;
import com.aolo.auth.vo.MerchantLoginVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商家账号认证服务。
 */
@Service
public class MerchantAuthService {

    private final MerchantUserMapper merchantUserMapper;
    private final MerchantMapper merchantMapper;
    private final StoreMapper storeMapper;
    private final PasswordEncoder passwordEncoder;
    private final StpLogic merchantStpLogic;
    private final MerchantPermissionService merchantPermissionService;

    public MerchantAuthService(MerchantUserMapper merchantUserMapper,
                               MerchantMapper merchantMapper,
                               StoreMapper storeMapper,
                               PasswordEncoder passwordEncoder,
                               @Qualifier("merchantStpLogic") StpLogic merchantStpLogic,
                               MerchantPermissionService merchantPermissionService) {
        this.merchantUserMapper = merchantUserMapper;
        this.merchantMapper = merchantMapper;
        this.storeMapper = storeMapper;
        this.passwordEncoder = passwordEncoder;
        this.merchantStpLogic = merchantStpLogic;
        this.merchantPermissionService = merchantPermissionService;
    }

    public MerchantLoginVO login(MerchantLoginDTO dto) {
        MerchantUser user = merchantUserMapper.selectOne(new LambdaQueryWrapper<MerchantUser>()
                .eq(MerchantUser::getUsername, dto.getUsername()));
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号或密码错误");
        }
        if (!"NORMAL".equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家账号已被禁用");
        }

        Merchant merchant = merchantMapper.selectById(user.getMerchantId());
        if (merchant == null || !"APPROVED".equals(merchant.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家尚未通过审核或已被禁用");
        }

        merchantStpLogic.login(user.getId());
        boolean hasStore = storeMapper.selectCount(new LambdaQueryWrapper<Store>()
                .eq(Store::getMerchantId, user.getMerchantId())) > 0;
        List<String> permissions = merchantPermissionService.permissionsOf(user.getId());
        MerchantUserVO userVO = MerchantUserVO.from(user, merchant.getMerchantName());
        userVO.setPermissions(permissions);

        MerchantLoginVO vo = new MerchantLoginVO();
        vo.setToken(merchantStpLogic.getTokenValue());
        vo.setMerchantUser(userVO);
        vo.setMerchantId(user.getMerchantId());
        vo.setRoleKey(user.getRoleKey());
        vo.setHasStore(hasStore);
        vo.setPermissions(permissions);
        return vo;
    }

    public void logout() {
        merchantStpLogic.logout();
    }

    public MerchantUserVO profile() {
        Long userId = merchantStpLogic.getLoginIdAsLong();
        MerchantUser user = merchantUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        Merchant merchant = merchantMapper.selectById(user.getMerchantId());
        MerchantUserVO vo = MerchantUserVO.from(user, merchant == null ? null : merchant.getMerchantName());
        vo.setPermissions(merchantPermissionService.permissionsOf(user.getId()));
        return vo;
    }

    @Transactional
    public void changePassword(MerchantPasswordDTO dto) {
        Long userId = merchantStpLogic.getLoginIdAsLong();
        MerchantUser user = merchantUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "原密码错误");
        }

        MerchantUser update = new MerchantUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        merchantUserMapper.updateById(update);
        // 改密后注销全部旧会话，避免泄露的旧 Token 继续可用
        merchantStpLogic.logout(userId);
    }
}
