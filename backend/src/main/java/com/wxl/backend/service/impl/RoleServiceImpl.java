package com.wxl.backend.service.impl;

import java.util.List;
import java.util.Objects;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wxl.backend.common.BusinessException;
import com.wxl.backend.common.PermissionErrorCode;
import com.wxl.backend.common.ResultCode;
import com.wxl.backend.common.RoleErrorCode;
import com.wxl.backend.dto.PageResult;
import com.wxl.backend.dto.RoleCreateRequest;
import com.wxl.backend.dto.RoleOptionVO;
import com.wxl.backend.dto.RolePageQuery;
import com.wxl.backend.dto.RoleUpdateRequest;
import com.wxl.backend.dto.RoleVO;
import com.wxl.backend.entity.SysPermission;
import com.wxl.backend.entity.SysRole;
import com.wxl.backend.entity.SysRolePermission;
import com.wxl.backend.entity.SysUserRole;
import com.wxl.backend.mapper.SysPermissionMapper;
import com.wxl.backend.mapper.SysRoleMapper;
import com.wxl.backend.mapper.SysRolePermissionMapper;
import com.wxl.backend.mapper.SysUserRoleMapper;
import com.wxl.backend.service.RoleService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class RoleServiceImpl implements RoleService {

    private static final long MAX_PAGE_SIZE = 100;
    private static final int STATUS_NORMAL = 1;
    private static final int DEFAULT_STATUS = 1;
    /** 内置管理员角色标识，不允许删除或修改 */
    private static final String ROLE_KEY_ADMIN = "admin";
    /** 内置普通用户角色标识 */
    private static final String ROLE_KEY_USER = "user";

    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysPermissionMapper permissionMapper;

    public RoleServiceImpl(SysRoleMapper roleMapper,
                           SysUserRoleMapper userRoleMapper,
                           SysRolePermissionMapper rolePermissionMapper,
                           SysPermissionMapper permissionMapper) {
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.permissionMapper = permissionMapper;
    }

    @Override
    public PageResult<RoleVO> page(RolePageQuery query) {
        long pageNum = Math.max(1, query.getPageNum());
        long pageSize = Math.min(MAX_PAGE_SIZE, Math.max(1, query.getPageSize()));

        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<SysRole>()
                .like(StringUtils.hasText(query.getRoleName()), SysRole::getRoleName, query.getRoleName())
                .like(StringUtils.hasText(query.getRoleKey()), SysRole::getRoleKey, query.getRoleKey())
                .eq(query.getStatus() != null, SysRole::getStatus, query.getStatus())
                .orderByAsc(SysRole::getSort)
                .orderByAsc(SysRole::getRoleId);

        Page<SysRole> page = roleMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<RoleVO> records = page.getRecords().stream().map(this::toVO).toList();
        return new PageResult<>(page.getCurrent(), page.getSize(), page.getTotal(), page.getPages(), records);
    }

    @Override
    public List<RoleOptionVO> options() {
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .eq(SysRole::getStatus, STATUS_NORMAL)
                        .orderByAsc(SysRole::getSort)
                        .orderByAsc(SysRole::getRoleId))
                .stream()
                .map(role -> new RoleOptionVO(role.getRoleId(), role.getRoleName(), role.getRoleKey()))
                .toList();
    }

    @Override
    public RoleVO detail(Long roleId) {
        return toVO(requireRole(roleId));
    }

    @Override
    public RoleVO create(RoleCreateRequest request) {
        String roleKey = request.roleKey().trim();
        ensureRoleKeyUnique(roleKey, null);

        SysRole role = new SysRole();
        role.setRoleName(request.roleName().trim());
        role.setRoleKey(roleKey);
        role.setSort(request.sort() == null ? 0 : request.sort());
        role.setStatus(request.status() == null ? DEFAULT_STATUS : request.status());
        role.setRemark(request.remark());
        role.setIsDeleted(0);
        try {
            roleMapper.insert(role);
        } catch (DuplicateKeyException ex) {
            // 并发创建同一角色标识时唯一键兜底
            throw new BusinessException(RoleErrorCode.ROLE_KEY_DUPLICATED);
        }

        log.info("新增角色 roleId={} roleKey={}", role.getRoleId(), roleKey);
        return toVO(role);
    }

    @Override
    public RoleVO update(Long roleId, RoleUpdateRequest request) {
        SysRole role = requireRole(roleId);
        String roleKey = request.roleKey().trim();
        int status = request.status() == null ? DEFAULT_STATUS : request.status();
        if (ROLE_KEY_ADMIN.equals(role.getRoleKey())
                && (!ROLE_KEY_ADMIN.equals(roleKey) || status != STATUS_NORMAL)) {
            throw new BusinessException(RoleErrorCode.BUILT_IN_ROLE_PROTECTED);
        }
        ensureRoleKeyUnique(roleKey, roleId);

        role.setRoleName(request.roleName().trim());
        role.setRoleKey(roleKey);
        role.setSort(request.sort() == null ? 0 : request.sort());
        role.setStatus(status);
        role.setRemark(request.remark());
        try {
            roleMapper.updateById(role);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(RoleErrorCode.ROLE_KEY_DUPLICATED);
        }

        log.info("编辑角色 roleId={} roleKey={}", roleId, roleKey);
        return toVO(requireRole(roleId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请选择要删除的角色");
        }
        List<Long> ids = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请选择要删除的角色");
        }

        List<SysRole> roles = roleMapper.selectByIds(ids);
        for (SysRole role : roles) {
            if (ROLE_KEY_ADMIN.equals(role.getRoleKey())) {
                throw new BusinessException(RoleErrorCode.BUILT_IN_ROLE_PROTECTED);
            }
        }

        Long bound = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getRoleId, ids));
        if (bound != null && bound > 0) {
            throw new BusinessException(RoleErrorCode.ROLE_ASSIGNED_TO_USER);
        }

        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                .in(SysRolePermission::getRoleId, ids));
        int deleted = roleMapper.deleteByIds(ids);
        log.info("批量删除角色 count={} requested={}", deleted, ids.size());
    }

    @Override
    public List<Long> permissionIds(Long roleId) {
        requireRole(roleId);
        return rolePermissionMapper.selectList(new LambdaQueryWrapper<SysRolePermission>()
                        .eq(SysRolePermission::getRoleId, roleId))
                .stream()
                .map(SysRolePermission::getPermissionId)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignPermissions(Long roleId, List<Long> permissionIds) {
        requireRole(roleId);
        List<Long> ids = permissionIds == null ? List.of() : permissionIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (!ids.isEmpty()) {
            List<SysPermission> permissions = permissionMapper.selectByIds(ids);
            if (permissions.size() != ids.size()) {
                throw new BusinessException(PermissionErrorCode.PERMISSION_NOT_FOUND);
            }
        }

        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                .eq(SysRolePermission::getRoleId, roleId));
        for (Long permissionId : ids) {
            SysRolePermission relation = new SysRolePermission();
            relation.setRoleId(roleId);
            relation.setPermissionId(permissionId);
            rolePermissionMapper.insert(relation);
        }

        log.info("分配角色权限 roleId={} permissionCount={}", roleId, ids.size());
    }

    @Override
    public List<String> roleKeysOfUser(Long userId) {
        List<Long> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, userId))
                .stream()
                .map(SysUserRole::getRoleId)
                .distinct()
                .toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .in(SysRole::getRoleId, roleIds)
                        .eq(SysRole::getStatus, STATUS_NORMAL)
                        .orderByAsc(SysRole::getSort))
                .stream()
                .map(SysRole::getRoleKey)
                .toList();
    }

    @Override
    public void assignDefaultUserRole(Long userId) {
        SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleKey, ROLE_KEY_USER));
        if (role == null) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "内置普通用户角色不存在，请先执行 RBAC 初始化脚本");
        }
        SysUserRole relation = new SysUserRole();
        relation.setUserId(userId);
        relation.setRoleId(role.getRoleId());
        userRoleMapper.insert(relation);
    }

    private SysRole requireRole(Long roleId) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(RoleErrorCode.ROLE_NOT_FOUND);
        }
        return role;
    }

    private void ensureRoleKeyUnique(String roleKey, Long excludeRoleId) {
        Long count = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleKey, roleKey)
                .ne(excludeRoleId != null, SysRole::getRoleId, excludeRoleId));
        if (count != null && count > 0) {
            throw new BusinessException(RoleErrorCode.ROLE_KEY_DUPLICATED);
        }
    }

    private RoleVO toVO(SysRole role) {
        return new RoleVO(
                role.getRoleId(),
                role.getRoleName(),
                role.getRoleKey(),
                role.getSort(),
                role.getStatus(),
                role.getRemark(),
                role.getCreateTime(),
                role.getUpdateTime());
    }
}
