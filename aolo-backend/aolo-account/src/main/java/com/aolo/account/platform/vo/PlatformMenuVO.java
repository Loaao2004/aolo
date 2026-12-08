package com.aolo.account.platform.vo;

import com.aolo.account.platform.entity.PlatformMenu;
import lombok.Data;

/**
 * 平台菜单返回对象。
 */
@Data
public class PlatformMenuVO {

    private Long id;
    private Long parentId;
    private String menuKey;
    private String name;
    private String path;
    private String permission;
    private String type;
    private String icon;
    private Integer sortOrder;
    private String status;

    public static PlatformMenuVO from(PlatformMenu menu) {
        PlatformMenuVO vo = new PlatformMenuVO();
        vo.setId(menu.getId());
        vo.setParentId(menu.getParentId());
        vo.setMenuKey(menu.getMenuKey());
        vo.setName(menu.getName());
        vo.setPath(menu.getPath());
        vo.setPermission(menu.getPermission());
        vo.setType(menu.getType());
        vo.setIcon(menu.getIcon());
        vo.setSortOrder(menu.getSortOrder());
        vo.setStatus(menu.getStatus());
        return vo;
    }
}
