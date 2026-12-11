package com.wxl.backend.service;

import java.util.List;

import com.wxl.backend.dto.PageResult;
import com.wxl.backend.dto.RoleCreateRequest;
import com.wxl.backend.dto.RoleOptionVO;
import com.wxl.backend.dto.RolePageQuery;
import com.wxl.backend.dto.RoleUpdateRequest;
import com.wxl.backend.dto.RoleVO;

/**
 * 角色管理服务。
 */
public interface RoleService {

    /**
     * 分页查询，支持角色名称、角色标识模糊匹配与状态过滤。
     */
    PageResult<RoleVO> page(RolePageQuery query);

    /**
     * 启用状态的角色选项，按显示顺序排列。
     */
    List<RoleOptionVO> options();

    RoleVO detail(Long roleId);

    RoleVO create(RoleCreateRequest request);

    RoleVO update(Long roleId, RoleUpdateRequest request);

    /**
     * 批量删除：已分配给用户的角色不允许删除，删除时同步清理角色权限关联。
     */
    void batchDelete(List<Long> roleIds);

    /**
     * 角色已分配的权限ID列表。
     */
    List<Long> permissionIds(Long roleId);

    /**
     * 全量覆盖角色权限，传空列表表示清空。
     */
    void assignPermissions(Long roleId, List<Long> permissionIds);

    /**
     * 用户当前生效的角色标识（仅启用状态的角色，按显示顺序排列）。
     */
    List<String> roleKeysOfUser(Long userId);

    /**
     * 为用户绑定内置普通用户角色，用于注册和新增用户未指定角色的场景。
     */
    void assignDefaultUserRole(Long userId);
}
