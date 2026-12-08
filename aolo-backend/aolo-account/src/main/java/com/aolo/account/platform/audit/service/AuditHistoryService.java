package com.aolo.account.platform.audit.service;

import com.aolo.account.platform.audit.entity.AuditHistory;
import com.aolo.account.platform.audit.mapper.AuditHistoryMapper;
import com.aolo.account.platform.audit.vo.AuditHistoryVO;
import com.aolo.account.platform.entity.PlatformUser;
import com.aolo.account.platform.mapper.PlatformUserMapper;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 审核历史服务。
 */
@Service
public class AuditHistoryService {

    private final AuditHistoryMapper auditHistoryMapper;
    private final PlatformUserMapper platformUserMapper;

    public AuditHistoryService(AuditHistoryMapper auditHistoryMapper,
                               PlatformUserMapper platformUserMapper) {
        this.auditHistoryMapper = auditHistoryMapper;
        this.platformUserMapper = platformUserMapper;
    }

    public void record(String bizType, Long bizId, Long merchantId, String bizNo, String bizName,
                       String action, String remark, Long operatorId) {
        AuditHistory history = new AuditHistory();
        history.setBizType(bizType);
        history.setBizId(bizId);
        history.setMerchantId(merchantId);
        history.setBizNo(bizNo);
        history.setBizName(bizName);
        history.setAction(action);
        history.setRemark(remark);
        history.setOperatorId(operatorId);
        if (operatorId != null) {
            PlatformUser user = platformUserMapper.selectById(operatorId);
            history.setOperatorName(user == null ? null : user.getUsername());
        }
        auditHistoryMapper.insert(history);
    }

    public PageResult<AuditHistoryVO> page(String bizType, String action, String keyword, PageQuery pageQuery) {
        LambdaQueryWrapper<AuditHistory> wrapper = new LambdaQueryWrapper<AuditHistory>()
                .eq(StringUtils.hasText(bizType), AuditHistory::getBizType, bizType)
                .eq(StringUtils.hasText(action), AuditHistory::getAction, action)
                .and(StringUtils.hasText(keyword), w -> w
                        .like(AuditHistory::getBizName, keyword)
                        .or()
                        .like(AuditHistory::getBizNo, keyword))
                .orderByDesc(AuditHistory::getCreateTime)
                .orderByDesc(AuditHistory::getId);
        Page<AuditHistory> page = auditHistoryMapper.selectPage(
                new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper);
        List<AuditHistoryVO> list = page.getRecords().stream().map(AuditHistoryVO::from).toList();
        return PageResult.of(page.getCurrent(), page.getSize(), page.getTotal(), list);
    }
}
