package com.aolo.account.platform.audit.mapper;

import com.aolo.account.platform.audit.entity.AuditHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审核历史 Mapper。
 */
@Mapper
public interface AuditHistoryMapper extends BaseMapper<AuditHistory> {
}
