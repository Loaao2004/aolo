package com.aolo.account.merchant.penalty.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.penalty.dto.PenaltyCreateDTO;
import com.aolo.account.merchant.penalty.entity.MerchantPenalty;
import com.aolo.account.merchant.penalty.mapper.MerchantPenaltyMapper;
import com.aolo.account.merchant.penalty.vo.MerchantPenaltyVO;
import com.aolo.account.platform.entity.PlatformUser;
import com.aolo.account.platform.mapper.PlatformUserMapper;
import com.aolo.common.cache.CatalogCacheService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商家违规处罚服务。
 */
@Service
public class MerchantPenaltyService {

    private static final Set<String> SUSPEND_TYPES = Set.of("SUSPEND", "BAN");

    private final MerchantPenaltyMapper penaltyMapper;
    private final MerchantMapper merchantMapper;
    private final PlatformUserMapper platformUserMapper;
    private final CatalogCacheService catalogCache;

    public MerchantPenaltyService(MerchantPenaltyMapper penaltyMapper,
                                  MerchantMapper merchantMapper,
                                  PlatformUserMapper platformUserMapper,
                                  CatalogCacheService catalogCache) {
        this.penaltyMapper = penaltyMapper;
        this.merchantMapper = merchantMapper;
        this.platformUserMapper = platformUserMapper;
        this.catalogCache = catalogCache;
    }

    public PageResult<MerchantPenaltyVO> page(String status, Long merchantId, String keyword, PageQuery pageQuery) {
        LambdaQueryWrapper<MerchantPenalty> wrapper = new LambdaQueryWrapper<MerchantPenalty>()
                .eq(StringUtils.hasText(status), MerchantPenalty::getStatus, status)
                .eq(merchantId != null, MerchantPenalty::getMerchantId, merchantId)
                .like(StringUtils.hasText(keyword), MerchantPenalty::getReason, keyword)
                .orderByDesc(MerchantPenalty::getCreateTime)
                .orderByDesc(MerchantPenalty::getId);
        Page<MerchantPenalty> page = penaltyMapper.selectPage(
                new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper);
        List<Long> merchantIds = page.getRecords().stream()
                .map(MerchantPenalty::getMerchantId).distinct().toList();
        Map<Long, String> merchantNames = merchantIds.isEmpty() ? Map.of()
                : merchantMapper.selectBatchIds(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getMerchantName, (a, b) -> a));
        List<MerchantPenaltyVO> list = page.getRecords().stream().map(penalty -> {
            MerchantPenaltyVO vo = MerchantPenaltyVO.from(penalty);
            vo.setMerchantName(merchantNames.get(penalty.getMerchantId()));
            return vo;
        }).toList();
        return PageResult.of(page.getCurrent(), page.getSize(), page.getTotal(), list);
    }

    @Transactional
    public Long create(Long merchantId, PenaltyCreateDTO dto, Long operatorId) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商家不存在");
        }

        MerchantPenalty penalty = new MerchantPenalty();
        penalty.setMerchantId(merchantId);
        penalty.setPenaltyType(dto.getPenaltyType());
        penalty.setReason(dto.getReason());
        penalty.setStatus("ACTIVE");
        penalty.setStartTime(LocalDateTime.now());
        penalty.setEndTime(dto.getEndTime());
        penalty.setOperatorId(operatorId);
        penalty.setOperatorName(operatorName(operatorId));
        penaltyMapper.insert(penalty);

        if (SUSPEND_TYPES.contains(dto.getPenaltyType()) && !"DISABLED".equals(merchant.getStatus())) {
            Merchant update = new Merchant();
            update.setId(merchantId);
            update.setStatus("DISABLED");
            merchantMapper.updateById(update);
            catalogCache.evictMerchantChanged();
        }
        return penalty.getId();
    }

    @Transactional
    public void revoke(Long penaltyId, String reason, Long operatorId) {
        MerchantPenalty penalty = penaltyMapper.selectById(penaltyId);
        if (penalty == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "处罚记录不存在");
        }
        if (!"ACTIVE".equals(penalty.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "该处罚已撤销");
        }

        MerchantPenalty update = new MerchantPenalty();
        update.setId(penaltyId);
        update.setStatus("REVOKED");
        update.setRevokeTime(LocalDateTime.now());
        update.setRevokedBy(operatorId);
        update.setRevokeReason(reason);
        penaltyMapper.updateById(update);

        if (SUSPEND_TYPES.contains(penalty.getPenaltyType())) {
            Long active = penaltyMapper.selectCount(new LambdaQueryWrapper<MerchantPenalty>()
                    .eq(MerchantPenalty::getMerchantId, penalty.getMerchantId())
                    .eq(MerchantPenalty::getStatus, "ACTIVE")
                    .in(MerchantPenalty::getPenaltyType, SUSPEND_TYPES));
            Merchant merchant = merchantMapper.selectById(penalty.getMerchantId());
            if ((active == null || active == 0) && merchant != null && "DISABLED".equals(merchant.getStatus())) {
                Merchant restore = new Merchant();
                restore.setId(merchant.getId());
                restore.setStatus("APPROVED");
                merchantMapper.updateById(restore);
                catalogCache.evictMerchantChanged();
            }
        }
    }

    private String operatorName(Long operatorId) {
        if (operatorId == null) {
            return null;
        }
        PlatformUser user = platformUserMapper.selectById(operatorId);
        return user == null ? null : user.getUsername();
    }
}
