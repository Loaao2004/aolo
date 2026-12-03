package com.aolo.account.merchant.service;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.dto.SubAccountCreateDTO;
import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.MerchantUserMapper;
import com.aolo.account.merchant.vo.MerchantRoleVO;
import com.aolo.account.merchant.vo.MerchantUserVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商家子账号管理服务。
 */
@Service
public class MerchantSubAccountService {

    private static final List<MerchantRoleVO> ROLES = List.of(
            new MerchantRoleVO("MERCHANT_ADMIN", "商家管理员"),
            new MerchantRoleVO("MERCHANT_MANAGER", "商家经理"),
            new MerchantRoleVO("MERCHANT_STAFF", "商家员工"));

    private final MerchantUserMapper merchantUserMapper;
    private final MerchantMapper merchantMapper;
    private final PasswordEncoder passwordEncoder;
    private final StpLogic merchantStpLogic;

    public MerchantSubAccountService(MerchantUserMapper merchantUserMapper,
                                     MerchantMapper merchantMapper,
                                     PasswordEncoder passwordEncoder,
                                     @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.merchantUserMapper = merchantUserMapper;
        this.merchantMapper = merchantMapper;
        this.passwordEncoder = passwordEncoder;
        this.merchantStpLogic = merchantStpLogic;
    }

    public List<MerchantRoleVO> roles() {
        return ROLES;
    }

    public PageResult<MerchantUserVO> page(Long operatorUserId, PageQuery pageQuery) {
        Merchant operator = requireAdmin(operatorUserId);
        Page<MerchantUser> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<MerchantUser> result = merchantUserMapper.selectPage(page,
                new LambdaQueryWrapper<MerchantUser>()
                        .eq(MerchantUser::getMerchantId, operator.getId())
                        .orderByDesc(MerchantUser::getCreateTime));
        List<MerchantUserVO> list = result.getRecords().stream()
                .map(user -> MerchantUserVO.from(user, operator.getMerchantName()))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    @Transactional
    public Long create(Long operatorUserId, SubAccountCreateDTO dto) {
        Merchant operator = requireAdmin(operatorUserId);

        Long exists = merchantUserMapper.selectCount(new LambdaQueryWrapper<MerchantUser>()
                .eq(MerchantUser::getUsername, dto.getUsername()));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "登录账号已存在");
        }

        MerchantUser user = new MerchantUser();
        user.setMerchantId(operator.getId());
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRoleKey(dto.getRoleKey());
        user.setStatus("NORMAL");
        merchantUserMapper.insert(user);
        return user.getId();
    }

    @Transactional
    public void updateStatus(Long operatorUserId, Long id, String status) {
        Merchant operator = requireAdmin(operatorUserId);
        MerchantUser target = getTarget(operator, id);
        int updated = merchantUserMapper.update(null, new LambdaUpdateWrapper<MerchantUser>()
                .eq(MerchantUser::getId, target.getId())
                .ne(MerchantUser::getRoleKey, "MERCHANT_ADMIN")
                .set(MerchantUser::getStatus, status));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "子账号状态更新失败");
        }
        if ("DISABLED".equals(status)) {
            merchantStpLogic.logout(target.getId());
        }
    }

    @Transactional
    public void resetPassword(Long operatorUserId, Long id, String newPassword) {
        Merchant operator = requireAdmin(operatorUserId);
        MerchantUser target = getTarget(operator, id);
        merchantUserMapper.update(null, new LambdaUpdateWrapper<MerchantUser>()
                .eq(MerchantUser::getId, target.getId())
                .ne(MerchantUser::getRoleKey, "MERCHANT_ADMIN")
                .set(MerchantUser::getPassword, passwordEncoder.encode(newPassword)));
        merchantStpLogic.logout(target.getId());
    }

    private MerchantUser getTarget(Merchant operator, Long id) {
        MerchantUser target = merchantUserMapper.selectById(id);
        if (target == null || !operator.getId().equals(target.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "子账号不存在");
        }
        if ("MERCHANT_ADMIN".equals(target.getRoleKey())) {
            throw new BizException(ErrorCode.FORBIDDEN, "不能操作商家管理员账号");
        }
        return target;
    }

    private Merchant requireAdmin(Long merchantUserId) {
        MerchantUser user = merchantUserMapper.selectById(merchantUserId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!"NORMAL".equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家账号已被禁用");
        }
        if (!"MERCHANT_ADMIN".equals(user.getRoleKey())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有商家管理员可以管理子账号");
        }
        Merchant merchant = merchantMapper.selectById(user.getMerchantId());
        if (merchant == null || !"APPROVED".equals(merchant.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家已被禁用");
        }
        return merchant;
    }
}
