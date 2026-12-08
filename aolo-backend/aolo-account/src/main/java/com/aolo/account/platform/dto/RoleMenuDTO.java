package com.aolo.account.platform.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 角色菜单授权参数。
 */
@Data
public class RoleMenuDTO {

    @NotNull(message = "菜单列表不能为空")
    private List<Long> menuIds;
}
