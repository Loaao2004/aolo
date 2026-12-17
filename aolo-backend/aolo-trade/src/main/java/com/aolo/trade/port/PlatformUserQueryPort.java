package com.aolo.trade.port;

import java.util.List;

/**
 * Phase 3.6：平台通知收件人查询端口（启用中的平台账号 ID 列表）。
 * 交易/资金域数据层收口后不再直读账户域 platform_user 表，统一经账户服务内部 API 获取。
 */
public interface PlatformUserQueryPort {

    List<Long> activePlatformUserIds();
}
