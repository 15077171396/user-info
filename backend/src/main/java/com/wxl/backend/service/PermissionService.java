package com.wxl.backend.service;

import java.util.List;

import com.wxl.backend.dto.PermissionCreateRequest;
import com.wxl.backend.dto.PermissionUpdateRequest;
import com.wxl.backend.dto.PermissionVO;

/**
 * 权限管理服务：目录、菜单、按钮的树形维护。
 */
public interface PermissionService {

    /**
     * 全量权限树，按显示顺序排列。
     */
    List<PermissionVO> tree();

    PermissionVO detail(Long permissionId);

    PermissionVO create(PermissionCreateRequest request);

    PermissionVO update(Long permissionId, PermissionUpdateRequest request);

    /**
     * 删除权限：存在子权限时拒绝，删除时同步清理角色权限关联。
     */
    void delete(Long permissionId);

    /**
     * 用户当前生效的权限标识。admin 角色视为超级管理员，返回全部启用权限。
     */
    List<String> permissionCodesOfUser(Long userId);

    /**
     * 用户可见的菜单树（仅目录和菜单，不含按钮），自动补齐父级目录。
     */
    List<PermissionVO> menuTreeOfUser(Long userId);
}
