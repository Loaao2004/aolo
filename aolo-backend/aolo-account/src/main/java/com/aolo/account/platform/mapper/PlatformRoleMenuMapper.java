package com.aolo.account.platform.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色菜单关联 Mapper。
 */
@Mapper
public interface PlatformRoleMenuMapper {

    @Select("SELECT menu_id FROM platform_role_menu WHERE role_id = #{roleId}")
    List<Long> selectMenuIds(@Param("roleId") Long roleId);

    @Insert("INSERT IGNORE INTO platform_role_menu(role_id, menu_id) VALUES(#{roleId}, #{menuId})")
    int insertOne(@Param("roleId") Long roleId, @Param("menuId") Long menuId);

    @Delete("DELETE FROM platform_role_menu WHERE role_id = #{roleId}")
    int deleteByRoleId(@Param("roleId") Long roleId);
}
