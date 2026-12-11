package com.wxl.backend.service.impl;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wxl.backend.common.BusinessException;
import com.wxl.backend.common.PermissionErrorCode;
import com.wxl.backend.common.ResultCode;
import com.wxl.backend.dto.PermissionCreateRequest;
import com.wxl.backend.dto.PermissionUpdateRequest;
import com.wxl.backend.dto.PermissionVO;
import com.wxl.backend.entity.SysPermission;
import com.wxl.backend.entity.SysRole;
import com.wxl.backend.entity.SysRolePermission;
import com.wxl.backend.entity.SysUserRole;
import com.wxl.backend.mapper.SysPermissionMapper;
import com.wxl.backend.mapper.SysRoleMapper;
import com.wxl.backend.mapper.SysRolePermissionMapper;
import com.wxl.backend.mapper.SysUserRoleMapper;
import com.wxl.backend.service.PermissionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class PermissionServiceImpl implements PermissionService {

    private static final int TYPE_DIRECTORY = 1;
    private static final int TYPE_MENU = 2;
    private static final int TYPE_BUTTON = 3;
    private static final int DEFAULT_STATUS = 1;
    private static final int DEFAULT_VISIBLE = 1;
    private static final int STATUS_NORMAL = 1;
    private static final long ROOT_PARENT_ID = 0L;
    private static final String ROLE_KEY_ADMIN = "admin";

    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;

    public PermissionServiceImpl(SysPermissionMapper permissionMapper,
                                 SysRolePermissionMapper rolePermissionMapper,
                                 SysUserRoleMapper userRoleMapper,
                                 SysRoleMapper roleMapper) {
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
    }

    @Override
    public List<PermissionVO> tree() {
        return buildTree(listAllOrdered());
    }

    @Override
    public PermissionVO detail(Long permissionId) {
        return toVO(requirePermission(permissionId), List.of());
    }

    @Override
    public PermissionVO create(PermissionCreateRequest request) {
        Long parentId = normalizeParentId(request.parentId());
        validateParent(parentId, null);

        String perms = blankToNull(request.perms());
        String path = blankToNull(request.path());
        String component = blankToNull(request.component());
        validateShape(request.type(), perms, path, component);
        ensurePermsUnique(perms, null);

        SysPermission permission = new SysPermission();
        permission.setParentId(parentId);
        permission.setPermissionName(request.permissionName().trim());
        permission.setType(request.type());
        permission.setPerms(perms);
        permission.setPath(path);
        permission.setComponent(component);
        permission.setIcon(blankToNull(request.icon()));
        permission.setSort(request.sort() == null ? 0 : request.sort());
        permission.setVisible(request.visible() == null ? DEFAULT_VISIBLE : request.visible());
        permission.setStatus(request.status() == null ? DEFAULT_STATUS : request.status());
        permission.setIsDeleted(0);
        permissionMapper.insert(permission);

        log.info("新增权限 permissionId={} type={}", permission.getPermissionId(), permission.getType());
        return toVO(permission, List.of());
    }

    @Override
    public PermissionVO update(Long permissionId, PermissionUpdateRequest request) {
        SysPermission permission = requirePermission(permissionId);
        Long parentId = normalizeParentId(request.parentId());
        validateParent(parentId, permissionId);

        String perms = blankToNull(request.perms());
        String path = blankToNull(request.path());
        String component = blankToNull(request.component());
        validateShape(request.type(), perms, path, component);
        ensurePermsUnique(perms, permissionId);

        if (Integer.valueOf(TYPE_BUTTON).equals(request.type()) && hasChildren(permissionId)) {
            throw new BusinessException(PermissionErrorCode.PERMISSION_HAS_CHILDREN, "存在子权限，不能改为按钮类型");
        }

        permission.setParentId(parentId);
        permission.setPermissionName(request.permissionName().trim());
        permission.setType(request.type());
        permission.setPerms(perms);
        permission.setPath(path);
        permission.setComponent(component);
        permission.setIcon(blankToNull(request.icon()));
        permission.setSort(request.sort() == null ? 0 : request.sort());
        permission.setVisible(request.visible() == null ? DEFAULT_VISIBLE : request.visible());
        permission.setStatus(request.status() == null ? DEFAULT_STATUS : request.status());
        permissionMapper.updateById(permission);

        log.info("编辑权限 permissionId={} type={}", permissionId, permission.getType());
        return toVO(requirePermission(permissionId), List.of());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long permissionId) {
        requirePermission(permissionId);
        if (hasChildren(permissionId)) {
            throw new BusinessException(PermissionErrorCode.PERMISSION_HAS_CHILDREN);
        }

        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                .eq(SysRolePermission::getPermissionId, permissionId));
        permissionMapper.deleteById(permissionId);
        log.info("删除权限 permissionId={}", permissionId);
    }

    @Override
    public List<String> permissionCodesOfUser(Long userId) {
        List<Long> roleIds = activeRoleIdsOf(userId);
        if (roleIds.isEmpty()) {
            return List.of();
        }
        if (isAdmin(roleIds)) {
            return permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                            .eq(SysPermission::getStatus, STATUS_NORMAL)
                            .isNotNull(SysPermission::getPerms))
                    .stream()
                    .map(SysPermission::getPerms)
                    .filter(StringUtils::hasText)
                    .distinct()
                    .toList();
        }

        Set<Long> permissionIds = permissionIdsOfRoles(roleIds);
        if (permissionIds.isEmpty()) {
            return List.of();
        }
        return permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                        .in(SysPermission::getPermissionId, permissionIds)
                        .eq(SysPermission::getStatus, STATUS_NORMAL)
                        .isNotNull(SysPermission::getPerms))
                .stream()
                .map(SysPermission::getPerms)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    @Override
    public List<PermissionVO> menuTreeOfUser(Long userId) {
        List<Long> roleIds = activeRoleIdsOf(userId);
        List<SysPermission> all = permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .eq(SysPermission::getStatus, STATUS_NORMAL)
                .in(SysPermission::getType, List.of(TYPE_DIRECTORY, TYPE_MENU))
                .orderByAsc(SysPermission::getSort)
                .orderByAsc(SysPermission::getPermissionId));
        if (all.isEmpty()) {
            return List.of();
        }
        if (isAdmin(roleIds)) {
            return buildTree(all);
        }

        Set<Long> permitted = permissionIdsOfRoles(roleIds);
        if (permitted.isEmpty()) {
            return List.of();
        }

        // 权限只分配到菜单时，自动补齐祖先目录，保证树结构完整
        Map<Long, SysPermission> byId = all.stream()
                .collect(Collectors.toMap(SysPermission::getPermissionId, permission -> permission));
        Set<Long> included = new HashSet<>();
        for (SysPermission permission : all) {
            if (!permitted.contains(permission.getPermissionId())) {
                continue;
            }
            included.add(permission.getPermissionId());
            Long cursor = permission.getParentId();
            while (cursor != null && cursor != ROOT_PARENT_ID && included.add(cursor)) {
                SysPermission parent = byId.get(cursor);
                if (parent == null) {
                    break;
                }
                cursor = parent.getParentId();
            }
        }

        List<SysPermission> visible = all.stream()
                .filter(permission -> included.contains(permission.getPermissionId()))
                .toList();
        return buildTree(visible);
    }

    private SysPermission requirePermission(Long permissionId) {
        SysPermission permission = permissionMapper.selectById(permissionId);
        if (permission == null) {
            throw new BusinessException(PermissionErrorCode.PERMISSION_NOT_FOUND);
        }
        return permission;
    }

    private boolean hasChildren(Long permissionId) {
        Long count = permissionMapper.selectCount(new LambdaQueryWrapper<SysPermission>()
                .eq(SysPermission::getParentId, permissionId));
        return count != null && count > 0;
    }

    /**
     * 校验父节点：必须存在且不是按钮；编辑时不能挂到自身或自己的子孙节点下。
     */
    private void validateParent(Long parentId, Long selfId) {
        if (parentId == ROOT_PARENT_ID) {
            return;
        }
        SysPermission parent = permissionMapper.selectById(parentId);
        if (parent == null || Integer.valueOf(TYPE_BUTTON).equals(parent.getType())) {
            throw new BusinessException(PermissionErrorCode.PERMISSION_PARENT_INVALID);
        }
        if (selfId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new BusinessException(PermissionErrorCode.PERMISSION_CYCLE);
        }

        Long cursor = parent.getParentId();
        while (cursor != null && cursor != ROOT_PARENT_ID) {
            if (cursor.equals(selfId)) {
                throw new BusinessException(PermissionErrorCode.PERMISSION_CYCLE);
            }
            SysPermission ancestor = permissionMapper.selectById(cursor);
            if (ancestor == null) {
                break;
            }
            cursor = ancestor.getParentId();
        }
    }

    /**
     * 按类型校验必填项：目录要路由，菜单要路由和组件，按钮要权限标识。
     */
    private void validateShape(Integer type, String perms, String path, String component) {
        if (Integer.valueOf(TYPE_DIRECTORY).equals(type)) {
            if (!StringUtils.hasText(path)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "目录必须填写路由地址");
            }
            return;
        }
        if (Integer.valueOf(TYPE_MENU).equals(type)) {
            if (!StringUtils.hasText(path) || !StringUtils.hasText(component)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "菜单必须填写路由地址和组件路径");
            }
            return;
        }
        if (Integer.valueOf(TYPE_BUTTON).equals(type) && !StringUtils.hasText(perms)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "按钮必须填写权限标识");
        }
    }

    private void ensurePermsUnique(String perms, Long excludePermissionId) {
        if (!StringUtils.hasText(perms)) {
            return;
        }
        Long count = permissionMapper.selectCount(new LambdaQueryWrapper<SysPermission>()
                .eq(SysPermission::getPerms, perms)
                .ne(excludePermissionId != null, SysPermission::getPermissionId, excludePermissionId));
        if (count != null && count > 0) {
            throw new BusinessException(PermissionErrorCode.PERMISSION_PERMS_DUPLICATED);
        }
    }

    private List<SysPermission> listAllOrdered() {
        return permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .orderByAsc(SysPermission::getSort)
                .orderByAsc(SysPermission::getPermissionId));
    }

    private List<Long> activeRoleIdsOf(Long userId) {
        List<Long> boundRoleIds = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, userId))
                .stream()
                .map(SysUserRole::getRoleId)
                .distinct()
                .toList();
        if (boundRoleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .in(SysRole::getRoleId, boundRoleIds)
                        .eq(SysRole::getStatus, STATUS_NORMAL))
                .stream()
                .map(SysRole::getRoleId)
                .toList();
    }

    private boolean isAdmin(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return false;
        }
        Long count = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                .in(SysRole::getRoleId, roleIds)
                .eq(SysRole::getRoleKey, ROLE_KEY_ADMIN)
                .eq(SysRole::getStatus, STATUS_NORMAL));
        return count != null && count > 0;
    }

    private Set<Long> permissionIdsOfRoles(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return Set.of();
        }
        return rolePermissionMapper.selectList(new LambdaQueryWrapper<SysRolePermission>()
                        .in(SysRolePermission::getRoleId, roleIds))
                .stream()
                .map(SysRolePermission::getPermissionId)
                .collect(Collectors.toSet());
    }

    private List<PermissionVO> buildTree(List<SysPermission> permissions) {
        Set<Long> allIds = permissions.stream()
                .map(SysPermission::getPermissionId)
                .collect(Collectors.toSet());
        Map<Long, List<SysPermission>> byParent = permissions.stream()
                .collect(Collectors.groupingBy(this::parentOf));

        return permissions.stream()
                .filter(permission -> {
                    Long parentId = parentOf(permission);
                    return parentId == ROOT_PARENT_ID || !allIds.contains(parentId);
                })
                .map(permission -> toTreeVO(permission, byParent))
                .toList();
    }

    private PermissionVO toTreeVO(SysPermission permission, Map<Long, List<SysPermission>> byParent) {
        List<PermissionVO> children = byParent.getOrDefault(permission.getPermissionId(), List.of())
                .stream()
                .map(child -> toTreeVO(child, byParent))
                .toList();
        return toVO(permission, children);
    }

    private PermissionVO toVO(SysPermission permission, List<PermissionVO> children) {
        return new PermissionVO(
                permission.getPermissionId(),
                parentOf(permission),
                permission.getPermissionName(),
                permission.getType(),
                permission.getPerms(),
                permission.getPath(),
                permission.getComponent(),
                permission.getIcon(),
                permission.getSort(),
                permission.getVisible(),
                permission.getStatus(),
                permission.getCreateTime(),
                permission.getUpdateTime(),
                children);
    }

    private Long parentOf(SysPermission permission) {
        return permission.getParentId() == null ? ROOT_PARENT_ID : permission.getParentId();
    }

    private Long normalizeParentId(Long parentId) {
        return parentId == null ? ROOT_PARENT_ID : parentId;
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
