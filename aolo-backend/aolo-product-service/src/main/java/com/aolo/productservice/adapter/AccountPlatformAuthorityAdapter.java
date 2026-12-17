package com.aolo.productservice.adapter;

import com.aolo.client.account.AccountInternalClient;
import com.aolo.client.account.dto.AuditHistoryRecordCommand;
import com.aolo.product.port.PlatformAuthorityPort;
import org.springframework.stereotype.Component;

/**
 * 商品域 PlatformAuthorityPort 适配：经账户服务内部 API 写入通用审核历史（Phase 3.3 / 3.4）。
 */
@Component
public class AccountPlatformAuthorityAdapter implements PlatformAuthorityPort {

    private final AccountInternalClient accountInternalClient;

    public AccountPlatformAuthorityAdapter(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public void recordAudit(String bizType, Long bizId, Long merchantId, String bizNo, String bizName,
                            String action, String remark, Long operatorId) {
        AuditHistoryRecordCommand command = new AuditHistoryRecordCommand();
        command.setBizType(bizType);
        command.setBizId(bizId);
        command.setMerchantId(merchantId);
        command.setBizNo(bizNo);
        command.setBizName(bizName);
        command.setAction(action);
        command.setRemark(remark);
        command.setOperatorId(operatorId);
        accountInternalClient.recordAuditHistory(command);
    }
}
