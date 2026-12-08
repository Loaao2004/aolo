package com.aolo.account.platform.vo;

import com.aolo.account.platform.entity.PlatformRole;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 平台角色返回对象。
 */
@Data
public class PlatformRoleVO {

    private Long id;
    private String roleKey;
    private String roleName;
    private String description;
    private Boolean builtIn;
    private String status;
    private List<Long> menuIds;
    private LocalDateTime createTime;

    public static PlatformRoleVO from(PlatformRole role) {
        PlatformRoleVO vo = new PlatformRoleVO();
        vo.setId(role.getId());
        vo.setRoleKey(role.getRoleKey());
        vo.setRoleName(role.getRoleName());
        vo.setDescription(role.getDescription());
        vo.setBuiltIn(role.getBuiltIn() != null && role.getBuiltIn() == 1);
        vo.setStatus(role.getStatus());
        vo.setCreateTime(role.getCreateTime());
        return vo;
    }
}
