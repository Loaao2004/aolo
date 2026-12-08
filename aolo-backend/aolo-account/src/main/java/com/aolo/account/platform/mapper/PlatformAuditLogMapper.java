package com.aolo.account.platform.mapper;

import com.aolo.account.platform.entity.PlatformAuditLog;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台审计日志 Mapper。
 */
@Mapper
public interface PlatformAuditLogMapper extends BaseMapper<PlatformAuditLog> {
}
