package com.aolo.integration.product;

import com.aolo.account.platform.audit.service.AuditHistoryService;
import com.aolo.product.port.PlatformAuthorityPort;
import org.springframework.stereotype.Component;

/**
 * product.PlatformAuthorityPort 的本地适配：委托 account 域 AuditHistoryService。
 */
@Component
public class ProductPlatformAuthorityAdapter implements PlatformAuthorityPort {

    private final AuditHistoryService auditHistoryService;

    public ProductPlatformAuthorityAdapter(AuditHistoryService auditHistoryService) {
        this.auditHistoryService = auditHistoryService;
    }

    @Override
    public void recordAudit(String bizType, Long bizId, Long merchantId, String bizNo, String bizName,
                            String action, String remark, Long operatorId) {
        auditHistoryService.record(bizType, bizId, merchantId, bizNo, bizName, action, remark, operatorId);
    }
}
