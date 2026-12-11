package com.wxl.backend.config;

import java.util.List;

import cn.dev33.satoken.stp.StpInterface;
import com.wxl.backend.entity.SysUser;
import com.wxl.backend.mapper.SysUserMapper;
import com.wxl.backend.service.PermissionService;
import com.wxl.backend.service.RoleService;
import org.springframework.stereotype.Component;

/**
 * Sa-Token 权限数据源：角色取 sys_user_role -> sys_role，权限取 sys_role_permission -> sys_permission。
 * admin 角色视为超级管理员，拥有全部启用权限。
 * 仅状态正常（1）的用户返回角色和权限，禁用/锁定用户即时失去权限。
 */
@Component
public class StpInterfaceImpl implements StpInterface {

    private final SysUserMapper sysUserMapper;
    private final RoleService roleService;
    private final PermissionService permissionService;

    public StpInterfaceImpl(SysUserMapper sysUserMapper,
                            RoleService roleService,
                            PermissionService permissionService) {
        this.sysUserMapper = sysUserMapper;
        this.roleService = roleService;
        this.permissionService = permissionService;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Long userId = toUserId(loginId);
        if (!isActive(userId)) {
            return List.of();
        }
        return permissionService.permissionCodesOfUser(userId);
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = toUserId(loginId);
        if (!isActive(userId)) {
            return List.of();
        }
        return roleService.roleKeysOfUser(userId);
    }

    private Long toUserId(Object loginId) {
        return Long.valueOf(loginId.toString());
    }

    private boolean isActive(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        return user != null && Integer.valueOf(1).equals(user.getStatus());
    }
}
