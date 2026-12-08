package com.aolo.account.platform.vo;

import com.aolo.account.platform.entity.PlatformUser;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台账号返回对象，不包含密码。
 */
@Data
public class PlatformUserVO {

    private Long id;
    private String username;
    private String roleKey;
    private String roleName;
    private String status;
    private LocalDateTime createTime;

    public static PlatformUserVO from(PlatformUser user) {
        if (user == null) {
            return null;
        }
        PlatformUserVO vo = new PlatformUserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRoleKey(user.getRoleKey());
        vo.setStatus(user.getStatus());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}
