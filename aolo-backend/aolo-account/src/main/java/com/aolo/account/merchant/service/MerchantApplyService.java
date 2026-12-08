package com.aolo.account.merchant.service;

import com.aolo.account.merchant.dto.MerchantApplyDTO;
import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantApply;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantApplyMapper;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.MerchantUserMapper;
import com.aolo.account.merchant.vo.MerchantApplyResultVO;
import com.aolo.account.merchant.vo.MerchantApplyVO;
import com.aolo.account.platform.audit.service.AuditHistoryService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 商家入驻申请与审核服务。
 */
@Service
public class MerchantApplyService {

    private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final MerchantApplyMapper merchantApplyMapper;
    private final MerchantMapper merchantMapper;
    private final MerchantUserMapper merchantUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditHistoryService auditHistoryService;

    public MerchantApplyService(MerchantApplyMapper merchantApplyMapper,
                                MerchantMapper merchantMapper,
                                MerchantUserMapper merchantUserMapper,
                                PasswordEncoder passwordEncoder,
                                AuditHistoryService auditHistoryService) {
        this.merchantApplyMapper = merchantApplyMapper;
        this.merchantMapper = merchantMapper;
        this.merchantUserMapper = merchantUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.auditHistoryService = auditHistoryService;
    }

    @Transactional
    public MerchantApplyResultVO apply(MerchantApplyDTO dto) {
        Long userCount = merchantUserMapper.selectCount(new LambdaQueryWrapper<MerchantUser>()
                .eq(MerchantUser::getUsername, dto.getUsername()));
        if (userCount != null && userCount > 0) {
            throw new BizException(ErrorCode.CONFLICT, "登录账号已存在");
        }

        Long pendingCount = merchantApplyMapper.selectCount(new LambdaQueryWrapper<MerchantApply>()
                .eq(MerchantApply::getUsername, dto.getUsername())
                .eq(MerchantApply::getStatus, "PENDING"));
        if (pendingCount != null && pendingCount > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该账号已有待审核申请");
        }

        MerchantApply apply = new MerchantApply();
        apply.setApplyNo(generateNo("A"));
        apply.setMerchantName(dto.getMerchantName());
        apply.setContactName(dto.getContactName());
        apply.setContactPhone(dto.getContactPhone());
        apply.setUsername(dto.getUsername());
        apply.setPassword(passwordEncoder.encode(dto.getPassword()));
        apply.setLicenseNo(dto.getLicenseNo() == null ? "" : dto.getLicenseNo());
        apply.setLicenseImage(dto.getLicenseImage() == null ? "" : dto.getLicenseImage());
        apply.setStatus("PENDING");
        apply.setAuditRemark("");
        merchantApplyMapper.insert(apply);
        return new MerchantApplyResultVO(apply.getApplyNo(), apply.getStatus());
    }

    public PageResult<MerchantApplyVO> page(String status, String keyword, PageQuery pageQuery) {
        Page<MerchantApply> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<MerchantApply> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(MerchantApply::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(MerchantApply::getMerchantName, keyword)
                    .or().like(MerchantApply::getContactName, keyword)
                    .or().like(MerchantApply::getUsername, keyword));
        }
        wrapper.orderByDesc(MerchantApply::getCreateTime);

        Page<MerchantApply> result = merchantApplyMapper.selectPage(page, wrapper);
        List<MerchantApplyVO> list = result.getRecords().stream()
                .map(MerchantApplyVO::from)
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public MerchantApplyVO detail(Long id) {
        MerchantApply apply = merchantApplyMapper.selectById(id);
        if (apply == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "入驻申请不存在");
        }
        return MerchantApplyVO.from(apply);
    }

    @Transactional
    public void approve(Long id, Long reviewerId, String remark) {
        MerchantApply apply = getPendingApply(id);

        Long userCount = merchantUserMapper.selectCount(new LambdaQueryWrapper<MerchantUser>()
                .eq(MerchantUser::getUsername, apply.getUsername()));
        if (userCount != null && userCount > 0) {
            throw new BizException(ErrorCode.CONFLICT, "登录账号已存在");
        }

        LocalDateTime now = LocalDateTime.now();

        Merchant merchant = new Merchant();
        merchant.setMerchantNo(generateNo("M"));
        merchant.setMerchantName(apply.getMerchantName());
        merchant.setContactName(apply.getContactName());
        merchant.setContactPhone(apply.getContactPhone());
        merchant.setLicenseNo(apply.getLicenseNo());
        merchant.setLicenseImage(apply.getLicenseImage());
        merchant.setStatus("APPROVED");
        merchant.setAuditRemark(remark == null ? "" : remark);
        merchant.setAuditTime(now);
        merchantMapper.insert(merchant);

        MerchantUser user = new MerchantUser();
        user.setMerchantId(merchant.getId());
        user.setUsername(apply.getUsername());
        user.setPassword(apply.getPassword());
        user.setRoleKey("MERCHANT_ADMIN");
        user.setStatus("NORMAL");
        merchantUserMapper.insert(user);

        merchant.setOwnerUserId(user.getId());
        merchantMapper.updateById(merchant);

        int updated = merchantApplyMapper.update(null, new LambdaUpdateWrapper<MerchantApply>()
                .eq(MerchantApply::getId, id)
                .eq(MerchantApply::getStatus, "PENDING")
                .set(MerchantApply::getStatus, "APPROVED")
                .set(MerchantApply::getAuditRemark, remark == null ? "" : remark)
                .set(MerchantApply::getAuditTime, now)
                .set(MerchantApply::getReviewerId, reviewerId));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "申请状态已变化，审核失败");
        }
        auditHistoryService.record("MERCHANT", apply.getId(), merchant.getId(), apply.getApplyNo(),
                apply.getMerchantName(), "APPROVE", remark, reviewerId);
    }

    @Transactional
    public void reject(Long id, Long reviewerId, String remark) {
        MerchantApply apply = getPendingApply(id);
        int updated = merchantApplyMapper.update(null, new LambdaUpdateWrapper<MerchantApply>()
                .eq(MerchantApply::getId, id)
                .eq(MerchantApply::getStatus, "PENDING")
                .set(MerchantApply::getStatus, "REJECTED")
                .set(MerchantApply::getAuditRemark, remark == null ? "" : remark)
                .set(MerchantApply::getAuditTime, LocalDateTime.now())
                .set(MerchantApply::getReviewerId, reviewerId));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "申请状态已变化，审核失败");
        }
        auditHistoryService.record("MERCHANT", apply.getId(), null, apply.getApplyNo(),
                apply.getMerchantName(), "REJECT", remark, reviewerId);
    }

    private MerchantApply getPendingApply(Long id) {
        MerchantApply apply = merchantApplyMapper.selectById(id);
        if (apply == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "入驻申请不存在");
        }
        if (!"PENDING".equals(apply.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "申请状态不允许审核");
        }
        return apply;
    }

    private String generateNo(String prefix) {
        return prefix + NO_FORMATTER.format(LocalDateTime.now())
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
