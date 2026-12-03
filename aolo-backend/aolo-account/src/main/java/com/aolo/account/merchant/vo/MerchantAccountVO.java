package com.aolo.account.merchant.vo;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.Store;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台商家账号列表项。
 */
@Data
public class MerchantAccountVO {

    private Long id;
    private String merchantNo;
    private String merchantName;
    private String contactName;
    private String contactPhone;
    private String licenseNo;
    private String licenseImage;
    private String status;
    private String auditRemark;
    private LocalDateTime auditTime;
    private Long storeId;
    private String storeName;
    private LocalDateTime createTime;

    public static MerchantAccountVO from(Merchant merchant, Store store) {
        MerchantAccountVO vo = new MerchantAccountVO();
        vo.setId(merchant.getId());
        vo.setMerchantNo(merchant.getMerchantNo());
        vo.setMerchantName(merchant.getMerchantName());
        vo.setContactName(merchant.getContactName());
        vo.setContactPhone(merchant.getContactPhone());
        vo.setLicenseNo(merchant.getLicenseNo());
        vo.setLicenseImage(merchant.getLicenseImage());
        vo.setStatus(merchant.getStatus());
        vo.setAuditRemark(merchant.getAuditRemark());
        vo.setAuditTime(merchant.getAuditTime());
        if (store != null) {
            vo.setStoreId(store.getId());
            vo.setStoreName(store.getStoreName());
        }
        vo.setCreateTime(merchant.getCreateTime());
        return vo;
    }
}
