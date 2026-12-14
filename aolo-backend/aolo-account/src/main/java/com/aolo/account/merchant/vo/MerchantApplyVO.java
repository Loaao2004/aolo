package com.aolo.account.merchant.vo;

import com.aolo.account.merchant.entity.MerchantApply;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商家入驻申请返回对象，不包含密码。
 */
@Data
public class MerchantApplyVO {

    private Long id;
    private String applyNo;
    private String merchantName;
    private String contactName;
    private String contactPhone;
    private String username;
    private String licenseNo;
    private String licenseImage;
    private String status;
    private String auditRemark;
    private LocalDateTime auditTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static MerchantApplyVO from(MerchantApply apply) {
        if (apply == null) {
            return null;
        }
        MerchantApplyVO vo = new MerchantApplyVO();
        vo.setId(apply.getId());
        vo.setApplyNo(apply.getApplyNo());
        vo.setMerchantName(apply.getMerchantName());
        vo.setContactName(apply.getContactName());
        vo.setContactPhone(apply.getContactPhone());
        vo.setUsername(apply.getUsername());
        vo.setLicenseNo(apply.getLicenseNo());
        vo.setLicenseImage(apply.getLicenseImage());
        vo.setStatus(apply.getStatus());
        vo.setAuditRemark(apply.getAuditRemark());
        vo.setAuditTime(apply.getAuditTime());
        vo.setCreateTime(apply.getCreateTime());
        vo.setUpdateTime(apply.getUpdateTime());
        return vo;
    }
}
