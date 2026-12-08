package com.aolo.account.platform.service;

import com.aolo.account.platform.entity.PlatformAuditLog;
import com.aolo.account.platform.mapper.PlatformAuditLogMapper;
import com.aolo.account.platform.vo.PlatformAuditLogVO;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 平台操作审计日志服务。
 */
@Service
public class PlatformAuditService {

    private final PlatformAuditLogMapper auditLogMapper;

    public PlatformAuditService(PlatformAuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    public void save(PlatformAuditLog log) {
        auditLogMapper.insert(log);
    }

    public PageResult<PlatformAuditLogVO> page(String keyword, PageQuery pageQuery) {
        LambdaQueryWrapper<PlatformAuditLog> wrapper = new LambdaQueryWrapper<PlatformAuditLog>()
                .and(StringUtils.hasText(keyword), w -> w
                        .like(PlatformAuditLog::getUsername, keyword)
                        .or()
                        .like(PlatformAuditLog::getPath, keyword))
                .orderByDesc(PlatformAuditLog::getCreateTime)
                .orderByDesc(PlatformAuditLog::getId);
        Page<PlatformAuditLog> page = auditLogMapper.selectPage(
                new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper);
        List<PlatformAuditLogVO> list = page.getRecords().stream().map(PlatformAuditLogVO::from).toList();
        return PageResult.of(page.getCurrent(), page.getSize(), page.getTotal(), list);
    }
}
