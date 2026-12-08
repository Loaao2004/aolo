package com.aolo.account.platform.service;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.platform.dto.AccountStatusDTO;
import com.aolo.account.platform.dto.PlatformAccountCreateDTO;
import com.aolo.account.platform.dto.RoleSaveDTO;
import com.aolo.account.platform.entity.PlatformMenu;
import com.aolo.account.platform.entity.PlatformRole;
import com.aolo.account.platform.entity.PlatformUser;
import com.aolo.account.platform.mapper.PlatformMenuMapper;
import com.aolo.account.platform.mapper.PlatformRoleMapper;
import com.aolo.account.platform.mapper.PlatformRoleMenuMapper;
import com.aolo.account.platform.mapper.PlatformUserMapper;
import com.aolo.account.platform.vo.PlatformAccountVO;
import com.aolo.account.platform.vo.PlatformMenuVO;
import com.aolo.account.platform.vo.PlatformRoleVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 平台 RBAC：角色、菜单、账号与权限查询。
 */
@Service
public class PlatformRbacService {

    private static final String SUPER_ADMIN = "SUPER_ADMIN";

    private final PlatformRoleMapper roleMapper;
    private final PlatformMenuMapper menuMapper;
    private final PlatformRoleMenuMapper roleMenuMapper;
    private final PlatformUserMapper platformUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final StpLogic platformStpLogic;

    public PlatformRbacService(PlatformRoleMapper roleMapper,
                               PlatformMenuMapper menuMapper,
                               PlatformRoleMenuMapper roleMenuMapper,
                               PlatformUserMapper platformUserMapper,
                               PasswordEncoder passwordEncoder,
                               @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.roleMapper = roleMapper;
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.platformUserMapper = platformUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.platformStpLogic = platformStpLogic;
    }

    // ------------------------------------------------------------
    // 菜单与权限查询
    // ------------------------------------------------------------

    public List<PlatformMenuVO> allMenus() {
        return enabledMenus(null).stream().map(PlatformMenuVO::from).toList();
    }

    public List<PlatformMenuVO> menusOf(Long userId) {
        PlatformUser user = platformUserMapper.selectById(userId);
        if (user == null || !"NORMAL".equals(user.getStatus())) {
            return List.of();
        }
        if (SUPER_ADMIN.equals(user.getRoleKey())) {
            return enabledMenus(null).stream().map(PlatformMenuVO::from).toList();
        }
        PlatformRole role = findRole(user.getRoleKey());
        if (role == null || !"ENABLED".equals(role.getStatus())) {
            return List.of();
        }
        Set<Long> menuIds = new LinkedHashSet<>(roleMenuMapper.selectMenuIds(role.getId()));
        if (menuIds.isEmpty()) {
            return List.of();
        }
        return enabledMenus(menuIds).stream().map(PlatformMenuVO::from).toList();
    }

    public List<String> permissionsOf(Long userId) {
        return menusOf(userId).stream()
                .map(PlatformMenuVO::getPermission)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    public List<String> roleKeysOf(Long userId) {
        PlatformUser user = platformUserMapper.selectById(userId);
        if (user == null || !"NORMAL".equals(user.getStatus()) || !StringUtils.hasText(user.getRoleKey())) {
            return List.of();
        }
        if (SUPER_ADMIN.equals(user.getRoleKey())) {
            return List.of(SUPER_ADMIN);
        }
        PlatformRole role = findRole(user.getRoleKey());
        return role != null && "ENABLED".equals(role.getStatus())
                ? List.of(user.getRoleKey()) : List.of();
    }

    public String roleNameOf(String roleKey) {
        PlatformRole role = findRole(roleKey);
        return role == null ? roleKey : role.getRoleName();
    }

    private List<PlatformMenu> enabledMenus(Set<Long> menuIds) {
        LambdaQueryWrapper<PlatformMenu> wrapper = new LambdaQueryWrapper<PlatformMenu>()
                .eq(PlatformMenu::getStatus, "ENABLED")
                .orderByAsc(PlatformMenu::getSortOrder)
                .orderByAsc(PlatformMenu::getId);
        if (menuIds != null) {
            if (menuIds.isEmpty()) {
                return List.of();
            }
            wrapper.in(PlatformMenu::getId, menuIds);
        }
        return menuMapper.selectList(wrapper);
    }

    // ------------------------------------------------------------
    // 角色管理
    // ------------------------------------------------------------

    public List<PlatformRoleVO> listRoles() {
        List<PlatformRole> roles = roleMapper.selectList(new LambdaQueryWrapper<PlatformRole>()
                .orderByDesc(PlatformRole::getBuiltIn)
                .orderByAsc(PlatformRole::getId));
        List<Long> allMenuIds = menuMapper.selectList(null).stream().map(PlatformMenu::getId).toList();
        List<PlatformRoleVO> result = new ArrayList<>();
        for (PlatformRole role : roles) {
            PlatformRoleVO vo = PlatformRoleVO.from(role);
            vo.setMenuIds(SUPER_ADMIN.equals(role.getRoleKey())
                    ? allMenuIds : roleMenuMapper.selectMenuIds(role.getId()));
            result.add(vo);
        }
        return result;
    }

    @Transactional
    public Long createRole(RoleSaveDTO dto) {
        if (!StringUtils.hasText(dto.getRoleKey())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "角色标识不能为空");
        }
        if (findRole(dto.getRoleKey()) != null) {
            throw new BizException(ErrorCode.CONFLICT, "角色标识已存在");
        }
        PlatformRole role = new PlatformRole();
        role.setRoleKey(dto.getRoleKey());
        role.setRoleName(dto.getRoleName());
        role.setDescription(dto.getDescription());
        role.setBuiltIn(0);
        role.setStatus(StringUtils.hasText(dto.getStatus()) ? dto.getStatus() : "ENABLED");
        roleMapper.insert(role);
        return role.getId();
    }

    @Transactional
    public void updateRole(Long id, RoleSaveDTO dto) {
        PlatformRole role = requireRole(id);
        String status = StringUtils.hasText(dto.getStatus()) ? dto.getStatus() : role.getStatus();
        if (SUPER_ADMIN.equals(role.getRoleKey()) && "DISABLED".equals(status)) {
            throw new BizException(ErrorCode.CONFLICT, "超级管理员角色不能停用");
        }
        PlatformRole update = new PlatformRole();
        update.setId(id);
        update.setRoleName(dto.getRoleName());
        update.setDescription(dto.getDescription());
        update.setStatus(status);
        roleMapper.updateById(update);
    }

    @Transactional
    public void deleteRole(Long id) {
        PlatformRole role = requireRole(id);
        if (role.getBuiltIn() != null && role.getBuiltIn() == 1) {
            throw new BizException(ErrorCode.CONFLICT, "内置角色不能删除");
        }
        Long users = platformUserMapper.selectCount(new LambdaQueryWrapper<PlatformUser>()
                .eq(PlatformUser::getRoleKey, role.getRoleKey()));
        if (users != null && users > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该角色下仍有账号，无法删除");
        }
        roleMenuMapper.deleteByRoleId(id);
        roleMapper.deleteById(id);
    }

    public List<Long> roleMenuIds(Long roleId) {
        PlatformRole role = requireRole(roleId);
        if (SUPER_ADMIN.equals(role.getRoleKey())) {
            return menuMapper.selectList(null).stream().map(PlatformMenu::getId).toList();
        }
        return roleMenuMapper.selectMenuIds(roleId);
    }

    @Transactional
    public void assignMenus(Long roleId, List<Long> menuIds) {
        PlatformRole role = requireRole(roleId);
        if (SUPER_ADMIN.equals(role.getRoleKey())) {
            throw new BizException(ErrorCode.CONFLICT, "超级管理员默认拥有全部权限，无需配置");
        }
        Set<Long> ids = menuIds == null ? Set.of() : new LinkedHashSet<>(menuIds);
        if (!ids.isEmpty()) {
            Long count = menuMapper.selectCount(new LambdaQueryWrapper<PlatformMenu>().in(PlatformMenu::getId, ids));
            if (count == null || count != ids.size()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在无效的菜单");
            }
        }
        roleMenuMapper.deleteByRoleId(roleId);
        ids.forEach(menuId -> roleMenuMapper.insertOne(roleId, menuId));
    }

    // ------------------------------------------------------------
    // 平台账号管理
    // ------------------------------------------------------------

    public PageResult<PlatformAccountVO> pageAccounts(String keyword, String status, PageQuery pageQuery) {
        LambdaQueryWrapper<PlatformUser> wrapper = new LambdaQueryWrapper<PlatformUser>()
                .like(StringUtils.hasText(keyword), PlatformUser::getUsername, keyword)
                .eq(StringUtils.hasText(status), PlatformUser::getStatus, status)
                .orderByDesc(PlatformUser::getCreateTime)
                .orderByDesc(PlatformUser::getId);
        Page<PlatformUser> page = platformUserMapper.selectPage(
                new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper);
        Map<String, String> roleNames = roleMapper.selectList(null).stream()
                .collect(Collectors.toMap(PlatformRole::getRoleKey, PlatformRole::getRoleName, (a, b) -> a));
        List<PlatformAccountVO> list = page.getRecords().stream().map(user -> {
            PlatformAccountVO vo = PlatformAccountVO.from(user);
            vo.setRoleName(roleNames.get(user.getRoleKey()));
            return vo;
        }).toList();
        return PageResult.of(page.getCurrent(), page.getSize(), page.getTotal(), list);
    }

    @Transactional
    public Long createAccount(PlatformAccountCreateDTO dto) {
        Long exists = platformUserMapper.selectCount(new LambdaQueryWrapper<PlatformUser>()
                .eq(PlatformUser::getUsername, dto.getUsername()));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "登录账号已存在");
        }
        requireEnabledRole(dto.getRoleKey());
        PlatformUser user = new PlatformUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRoleKey(dto.getRoleKey());
        user.setStatus("NORMAL");
        platformUserMapper.insert(user);
        return user.getId();
    }

    @Transactional
    public void updateAccountStatus(Long operatorId, Long id, AccountStatusDTO dto) {
        PlatformUser target = requireUser(id);
        if (target.getId().equals(operatorId)) {
            throw new BizException(ErrorCode.CONFLICT, "不能操作当前登录账号");
        }
        if ("DISABLED".equals(dto.getStatus()) && SUPER_ADMIN.equals(target.getRoleKey())) {
            ensureAnotherSuperAdmin(target.getId());
        }
        PlatformUser update = new PlatformUser();
        update.setId(id);
        update.setStatus(dto.getStatus());
        platformUserMapper.updateById(update);
        if ("DISABLED".equals(dto.getStatus())) {
            platformStpLogic.logout(id);
        }
    }

    @Transactional
    public void updateAccountRole(Long operatorId, Long id, String roleKey) {
        PlatformUser target = requireUser(id);
        if (target.getId().equals(operatorId)) {
            throw new BizException(ErrorCode.CONFLICT, "不能修改当前登录账号的角色");
        }
        requireEnabledRole(roleKey);
        if (SUPER_ADMIN.equals(target.getRoleKey()) && !SUPER_ADMIN.equals(roleKey)) {
            ensureAnotherSuperAdmin(target.getId());
        }
        PlatformUser update = new PlatformUser();
        update.setId(id);
        update.setRoleKey(roleKey);
        platformUserMapper.updateById(update);
        platformStpLogic.logout(id);
    }

    @Transactional
    public void resetAccountPassword(Long operatorId, Long id, String newPassword) {
        PlatformUser target = requireUser(id);
        if (target.getId().equals(operatorId)) {
            throw new BizException(ErrorCode.CONFLICT, "请通过个人中心修改当前账号密码");
        }
        PlatformUser update = new PlatformUser();
        update.setId(id);
        update.setPassword(passwordEncoder.encode(newPassword));
        platformUserMapper.updateById(update);
        platformStpLogic.logout(id);
    }

    // ------------------------------------------------------------
    // 内部校验
    // ------------------------------------------------------------

    private PlatformRole findRole(String roleKey) {
        if (!StringUtils.hasText(roleKey)) {
            return null;
        }
        return roleMapper.selectOne(new LambdaQueryWrapper<PlatformRole>()
                .eq(PlatformRole::getRoleKey, roleKey));
    }

    private PlatformRole requireRole(Long id) {
        PlatformRole role = roleMapper.selectById(id);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在");
        }
        return role;
    }

    private PlatformRole requireEnabledRole(String roleKey) {
        PlatformRole role = findRole(roleKey);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在");
        }
        if (!"ENABLED".equals(role.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "角色已停用");
        }
        return role;
    }

    private PlatformUser requireUser(Long id) {
        PlatformUser user = platformUserMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        return user;
    }

    private void ensureAnotherSuperAdmin(Long excludeId) {
        Long others = platformUserMapper.selectCount(new LambdaQueryWrapper<PlatformUser>()
                .eq(PlatformUser::getRoleKey, SUPER_ADMIN)
                .eq(PlatformUser::getStatus, "NORMAL")
                .ne(PlatformUser::getId, excludeId));
        if (others == null || others == 0) {
            throw new BizException(ErrorCode.CONFLICT, "至少保留一个启用的超级管理员");
        }
    }
}
