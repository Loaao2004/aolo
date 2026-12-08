package com.aolo.account.merchant.penalty.vo;

import com.aolo.account.merchant.penalty.entity.MerchantPenalty;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商家处罚返回对象。
 */
@Data
public class MerchantPenaltyVO {

    private Long id;
    private Long merchantId;
    private String merchantName;
    private String penaltyType;
    private String reason;
    private String status;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String operatorName;
    private LocalDateTime revokeTime;
    private String revokeReason;
    private LocalDateTime createTime;

    public static MerchantPenaltyVO from(MerchantPenalty penalty) {
        MerchantPenaltyVO vo = new MerchantPenaltyVO();
        vo.setId(penalty.getId());
        vo.setMerchantId(penalty.getMerchantId());
        vo.setPenaltyType(penalty.getPenaltyType());
        vo.setReason(penalty.getReason());
        vo.setStatus(penalty.getStatus());
        vo.setStartTime(penalty.getStartTime());
        vo.setEndTime(penalty.getEndTime());
        vo.setOperatorName(penalty.getOperatorName());
        vo.setRevokeTime(penalty.getRevokeTime());
        vo.setRevokeReason(penalty.getRevokeReason());
        vo.setCreateTime(penalty.getCreateTime());
        return vo;
    }
}
