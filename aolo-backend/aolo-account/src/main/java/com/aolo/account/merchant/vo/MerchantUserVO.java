package com.aolo.account.merchant.vo;

import com.aolo.account.merchant.entity.MerchantUser;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 商家账号返回对象，不包含密码。
 */
@Data
public class MerchantUserVO {

    private Long id;
    private Long merchantId;
    private String merchantName;
    private String username;
    private String roleKey;
    private String status;
    private List<String> permissions;
    private LocalDateTime createTime;

    public static MerchantUserVO from(MerchantUser user, String merchantName) {
        if (user == null) {
            return null;
        }
        MerchantUserVO vo = new MerchantUserVO();
        vo.setId(user.getId());
        vo.setMerchantId(user.getMerchantId());
        vo.setMerchantName(merchantName);
        vo.setUsername(user.getUsername());
        vo.setRoleKey(user.getRoleKey());
        vo.setStatus(user.getStatus());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}
