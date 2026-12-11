package com.wxl.backend.service.impl;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.dev33.satoken.stp.StpUtil;
import com.wxl.backend.common.AuthErrorCode;
import com.wxl.backend.common.BusinessException;
import com.wxl.backend.common.ResultCode;
import com.wxl.backend.common.RoleErrorCode;
import com.wxl.backend.common.UserErrorCode;
import com.wxl.backend.dto.PageResult;
import com.wxl.backend.dto.RoleBriefVO;
import com.wxl.backend.dto.UserCreateRequest;
import com.wxl.backend.dto.UserPageQuery;
import com.wxl.backend.dto.UserUpdateRequest;
import com.wxl.backend.dto.UserVO;
import com.wxl.backend.entity.SysRole;
import com.wxl.backend.entity.SysUser;
import com.wxl.backend.entity.SysUserRole;
import com.wxl.backend.entity.UserAuth;
import com.wxl.backend.mapper.SysRoleMapper;
import com.wxl.backend.mapper.SysUserMapper;
import com.wxl.backend.mapper.SysUserRoleMapper;
import com.wxl.backend.mapper.UserAuthMapper;
import com.wxl.backend.service.AccountGuard;
import com.wxl.backend.service.UserService;
import com.wxl.backend.util.DesensitizeUtil;
import com.wxl.backend.util.TagJsonUtil;
import com.wxl.backend.util.TransactionUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class UserServiceImpl implements UserService {

    private static final String AUTH_TYPE_EMAIL_PASSWORD = "email_password";
    /** 管理员新增用户时的默认密码 */
    private static final String DEFAULT_PASSWORD = "abc123456";
    /** 分页上限，防止一次拉取过多数据 */
    private static final long MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_STATUS = 1;
    private static final String ROLE_ADMIN = "admin";
    private static final String ROLE_USER = "user";
    private static final int STATUS_NORMAL = 1;

    private final SysUserMapper sysUserMapper;
    private final UserAuthMapper userAuthMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final TagJsonUtil tagJsonUtil;
    private final AccountGuard accountGuard;

    public UserServiceImpl(SysUserMapper sysUserMapper,
                           UserAuthMapper userAuthMapper,
                           SysRoleMapper sysRoleMapper,
                           SysUserRoleMapper sysUserRoleMapper,
                           PasswordEncoder passwordEncoder,
                           TagJsonUtil tagJsonUtil,
                           AccountGuard accountGuard) {
        this.sysUserMapper = sysUserMapper;
        this.userAuthMapper = userAuthMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.tagJsonUtil = tagJsonUtil;
        this.accountGuard = accountGuard;
    }

    @Override
    public PageResult<UserVO> page(UserPageQuery query) {
        long pageNum = Math.max(1, query.getPageNum());
        long pageSize = Math.min(MAX_PAGE_SIZE, Math.max(1, query.getPageSize()));

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(query.getStatus() != null, SysUser::getStatus, query.getStatus())
                .eq(query.getUserId() != null, SysUser::getUserId, query.getUserId())
                .ge(query.getStartTime() != null, SysUser::getCreatedAt, query.getStartTime())
                .orderByDesc(SysUser::getCreatedAt)
                .orderByDesc(SysUser::getUserId);

        // 昵称模糊查询：转义 % _ 通配符，避免输入 "%" 时匹配全表
        if (StringUtils.hasText(query.getNickname())) {
            wrapper.apply("nickname LIKE {0} ESCAPE '!'", "%" + escapeLike(query.getNickname()) + "%");
        }
        // 结束时间为当天 00:00:00 时按整天处理，避免漏掉当天数据
        LocalDateTime endTime = query.getEndTime();
        if (endTime != null) {
            if (endTime.toLocalTime().equals(LocalTime.MIDNIGHT)) {
                wrapper.lt(SysUser::getCreatedAt, endTime.plusDays(1));
            } else {
                wrapper.le(SysUser::getCreatedAt, endTime);
            }
        }

        Page<SysUser> page = sysUserMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<SysUser> users = page.getRecords();
        Map<Long, String> emailMap = loadEmails(users);
        Map<Long, List<RoleBriefVO>> roleMap = loadRoles(users);
        List<UserVO> records = users.stream()
                .map(user -> toVO(user, emailMap.get(user.getUserId()),
                        roleMap.getOrDefault(user.getUserId(), List.of())))
                .toList();

        return new PageResult<>(page.getCurrent(), page.getSize(), page.getTotal(), page.getPages(), records);
    }

    @Override
    public UserVO detail(Long userId) {
        return toVO(requireUser(userId), loadEmail(userId), rolesOfUser(userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO create(UserCreateRequest request) {
        String email = normalizeEmail(request.email());
        Long exists = userAuthMapper.selectCount(new LambdaQueryWrapper<UserAuth>()
                .eq(UserAuth::getAuthValue, email));
        if (exists != null && exists > 0) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        SysUser user = new SysUser();
        user.setNickname(request.nickname().trim());
        user.setStatus(request.status() == null ? DEFAULT_STATUS : request.status());
        user.setIsDeleted(0);
        sysUserMapper.insert(user);

        UserAuth auth = new UserAuth();
        auth.setUserId(user.getUserId());
        auth.setAuthType(AUTH_TYPE_EMAIL_PASSWORD);
        auth.setAuthValue(email);
        auth.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        auth.setVerified(1);
        try {
            userAuthMapper.insert(auth);
        } catch (DuplicateKeyException ex) {
            // 并发创建同一邮箱时唯一键兜底
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        replaceUserRoles(user.getUserId(), resolveCreateRoleIds(request.roleIds()));
        log.info("管理员新增用户 userId={} email={}", user.getUserId(), email);
        return toVO(user, email, rolesOfUser(user.getUserId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO update(Long userId, UserUpdateRequest request) {
        SysUser existing = requireUser(userId);
        List<Long> currentRoleIds = boundRoleIds(userId);
        List<Long> newRoleIds = request.roleIds() == null
                ? currentRoleIds
                : normalizeRoleIds(request.roleIds());
        if (request.roleIds() != null) {
            validateRoles(newRoleIds);
        }
        Integer newStatus = request.status();
        ensureLastAdminProtected(existing, currentRoleIds, newRoleIds, newStatus);

        LambdaUpdateWrapper<SysUser> wrapper = new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .set(SysUser::getNickname, request.nickname().trim())
                .set(SysUser::getStatus, newStatus);
        if (request.avatar() != null) {
            wrapper.set(SysUser::getAvatar, blankToNull(request.avatar()));
        }
        if (request.bio() != null) {
            wrapper.set(SysUser::getBio, blankToNull(request.bio()));
        }
        if (request.gender() != null) {
            wrapper.set(SysUser::getGender, request.gender());
        }
        if (request.birthday() != null) {
            wrapper.set(SysUser::getBirthday, request.birthday());
        }
        if (request.tags() != null) {
            wrapper.set(SysUser::getTags, request.tags().isEmpty() ? null : tagJsonUtil.toJson(request.tags()));
        }
        sysUserMapper.update(new SysUser(), wrapper);

        if (request.roleIds() != null) {
            replaceUserRoles(userId, newRoleIds);
        }
        if (!newStatus.equals(existing.getStatus())) {
            TransactionUtils.afterCommit(() -> {
                accountGuard.evict(userId);
                if (!Integer.valueOf(STATUS_NORMAL).equals(newStatus)) {
                    StpUtil.kickout(userId);
                }
            });
        }

        return toVO(requireUser(userId), loadEmail(userId), rolesOfUser(userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请选择要删除的用户");
        }
        List<Long> distinctIds = userIds.stream().distinct().toList();
        ensureNotDeletingAllAdmins(distinctIds);

        int deleted = sysUserMapper.deleteByIds(distinctIds);
        // 删除用户后清理角色绑定，避免残留关联阻塞角色删除
        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, distinctIds));
        // 删除后立即吊销这些账号的登录态
        TransactionUtils.afterCommit(() -> {
            for (Long id : distinctIds) {
                accountGuard.evict(id);
                StpUtil.kickout(id);
            }
        });
        log.info("批量删除用户 count={} requested={}", deleted, distinctIds.size());
    }

    /**
     * 新增用户未指定角色时分配内置普通用户角色。
     */
    private List<Long> resolveCreateRoleIds(List<Long> requested) {
        List<Long> roleIds = requested == null ? List.of() : normalizeRoleIds(requested);
        if (!roleIds.isEmpty()) {
            validateRoles(roleIds);
            return roleIds;
        }
        SysRole defaultRole = sysRoleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleKey, ROLE_USER));
        if (defaultRole == null) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "内置普通用户角色不存在，请先执行 RBAC 初始化脚本");
        }
        return List.of(defaultRole.getRoleId());
    }

    private List<Long> normalizeRoleIds(List<Long> roleIds) {
        return roleIds.stream().filter(Objects::nonNull).distinct().toList();
    }

    private void validateRoles(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return;
        }
        List<SysRole> roles = sysRoleMapper.selectByIds(roleIds);
        if (roles.size() != roleIds.size()) {
            throw new BusinessException(RoleErrorCode.ROLE_NOT_FOUND);
        }
        boolean disabled = roles.stream()
                .anyMatch(role -> !Integer.valueOf(STATUS_NORMAL).equals(role.getStatus()));
        if (disabled) {
            throw new BusinessException(RoleErrorCode.ROLE_DISABLED);
        }
    }

    private void replaceUserRoles(Long userId, List<Long> roleIds) {
        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getUserId, userId));
        for (Long roleId : roleIds) {
            SysUserRole relation = new SysUserRole();
            relation.setUserId(userId);
            relation.setRoleId(roleId);
            sysUserRoleMapper.insert(relation);
        }
    }

    private List<Long> boundRoleIds(Long userId) {
        return sysUserRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, userId))
                .stream()
                .map(SysUserRole::getRoleId)
                .distinct()
                .toList();
    }

    private List<RoleBriefVO> rolesOfUser(Long userId) {
        List<Long> roleIds = boundRoleIds(userId);
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return sysRoleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .in(SysRole::getRoleId, roleIds)
                        .orderByAsc(SysRole::getSort)
                        .orderByAsc(SysRole::getRoleId))
                .stream()
                .map(this::toRoleBrief)
                .toList();
    }

    /**
     * 列表页批量加载角色，避免逐用户查询。
     */
    private Map<Long, List<RoleBriefVO>> loadRoles(List<SysUser> users) {
        if (users.isEmpty()) {
            return Map.of();
        }
        List<Long> userIds = users.stream().map(SysUser::getUserId).toList();
        List<SysUserRole> relations = sysUserRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, userIds));
        if (relations.isEmpty()) {
            return Map.of();
        }

        List<Long> roleIds = relations.stream().map(SysUserRole::getRoleId).distinct().toList();
        Map<Long, SysRole> roleById = sysRoleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .in(SysRole::getRoleId, roleIds))
                .stream()
                .collect(Collectors.toMap(SysRole::getRoleId, role -> role));

        Map<Long, List<SysRole>> rolesByUser = new HashMap<>();
        for (SysUserRole relation : relations) {
            SysRole role = roleById.get(relation.getRoleId());
            if (role != null) {
                rolesByUser.computeIfAbsent(relation.getUserId(), key -> new ArrayList<>()).add(role);
            }
        }

        Map<Long, List<RoleBriefVO>> result = new HashMap<>();
        rolesByUser.forEach((userId, roles) -> {
            roles.sort(Comparator.comparing(SysRole::getSort, Comparator.nullsLast(Integer::compareTo)));
            result.put(userId, roles.stream().map(this::toRoleBrief).toList());
        });
        return result;
    }

    private RoleBriefVO toRoleBrief(SysRole role) {
        return new RoleBriefVO(role.getRoleId(), role.getRoleName(), role.getRoleKey());
    }

    /**
     * 兼容旧前端的单角色字段：有 admin 角色返回 admin，否则返回 user。
     */
    private String legacyRoleKey(List<RoleBriefVO> roles) {
        boolean admin = roles.stream().anyMatch(role -> ROLE_ADMIN.equals(role.roleKey()));
        return admin ? ROLE_ADMIN : ROLE_USER;
    }

    /**
     * 禁止把最后一个可用管理员降级、禁用或移除管理员角色，避免无人可管理系统。
     * 先对所有管理员用户行加锁，防止两个管理员同时操作绕过校验。
     */
    private void ensureLastAdminProtected(SysUser existing, List<Long> currentRoleIds,
                                          List<Long> newRoleIds, Integer newStatus) {
        boolean wasActiveAdmin = Integer.valueOf(STATUS_NORMAL).equals(existing.getStatus())
                && containsAdminRole(currentRoleIds);
        boolean willBeActiveAdmin = Integer.valueOf(STATUS_NORMAL).equals(newStatus)
                && containsAdminRole(newRoleIds);
        if (wasActiveAdmin && !willBeActiveAdmin) {
            lockActiveAdmins();
            if (countOtherActiveAdmins(existing.getUserId()) == 0) {
                throw new BusinessException(UserErrorCode.LAST_ADMIN_PROTECTED);
            }
        }
    }

    /**
     * 批量删除时，若删除后不再有可用管理员则拒绝。
     */
    private void ensureNotDeletingAllAdmins(List<Long> userIds) {
        SysRole admin = findAdminRole();
        if (admin == null) {
            return;
        }
        List<SysUser> targets = sysUserMapper.selectByIds(userIds);
        Set<Long> adminUserIds = sysUserRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getRoleId, admin.getRoleId()))
                .stream()
                .map(SysUserRole::getUserId)
                .collect(Collectors.toSet());
        long deletingActiveAdmins = targets.stream()
                .filter(user -> Integer.valueOf(STATUS_NORMAL).equals(user.getStatus())
                        && adminUserIds.contains(user.getUserId()))
                .count();
        if (deletingActiveAdmins == 0) {
            return;
        }
        lockActiveAdmins();
        Long totalActiveAdmins = countActiveAdmins(admin);
        if (totalActiveAdmins == null || deletingActiveAdmins >= totalActiveAdmins) {
            throw new BusinessException(UserErrorCode.LAST_ADMIN_PROTECTED);
        }
    }

    /** 锁定所有绑定管理员角色的用户行，串行化管理员变更 */
    private void lockActiveAdmins() {
        SysRole admin = findAdminRole();
        if (admin == null) {
            return;
        }
        List<Long> adminUserIds = sysUserRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getRoleId, admin.getRoleId()))
                .stream()
                .map(SysUserRole::getUserId)
                .distinct()
                .toList();
        if (adminUserIds.isEmpty()) {
            return;
        }
        sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getUserId, adminUserIds)
                .last("FOR UPDATE"));
    }

    private Long countActiveAdmins(SysRole admin) {
        List<Long> adminUserIds = sysUserRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getRoleId, admin.getRoleId()))
                .stream()
                .map(SysUserRole::getUserId)
                .distinct()
                .toList();
        if (adminUserIds.isEmpty()) {
            return 0L;
        }
        return sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getUserId, adminUserIds)
                .eq(SysUser::getStatus, STATUS_NORMAL));
    }

    private long countOtherActiveAdmins(Long excludeUserId) {
        SysRole admin = findAdminRole();
        if (admin == null) {
            return 0;
        }
        List<Long> adminUserIds = sysUserRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getRoleId, admin.getRoleId()))
                .stream()
                .map(SysUserRole::getUserId)
                .filter(userId -> !userId.equals(excludeUserId))
                .distinct()
                .toList();
        if (adminUserIds.isEmpty()) {
            return 0;
        }
        Long count = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getUserId, adminUserIds)
                .eq(SysUser::getStatus, STATUS_NORMAL));
        return count == null ? 0 : count;
    }

    private boolean containsAdminRole(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return false;
        }
        SysRole admin = findAdminRole();
        return admin != null && roleIds.contains(admin.getRoleId());
    }

    private SysRole findAdminRole() {
        return sysRoleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleKey, ROLE_ADMIN));
    }

    private SysUser requireUser(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private Map<Long, String> loadEmails(List<SysUser> users) {
        if (users.isEmpty()) {
            return Map.of();
        }
        List<Long> userIds = users.stream().map(SysUser::getUserId).toList();
        List<UserAuth> auths = userAuthMapper.selectList(new LambdaQueryWrapper<UserAuth>()
                .in(UserAuth::getUserId, userIds)
                .eq(UserAuth::getAuthType, AUTH_TYPE_EMAIL_PASSWORD));
        return auths.stream().collect(Collectors.toMap(
                UserAuth::getUserId, UserAuth::getAuthValue, (first, second) -> first));
    }

    private String loadEmail(Long userId) {
        UserAuth auth = userAuthMapper.selectOne(new LambdaQueryWrapper<UserAuth>()
                .eq(UserAuth::getUserId, userId)
                .eq(UserAuth::getAuthType, AUTH_TYPE_EMAIL_PASSWORD));
        return auth == null ? null : auth.getAuthValue();
    }

    private UserVO toVO(SysUser user, String email, List<RoleBriefVO> roles) {
        return new UserVO(
                user.getUserId(),
                user.getNickname(),
                user.getAvatar(),
                user.getBio(),
                user.getGender(),
                user.getBirthday(),
                tagJsonUtil.fromJson(user.getTags()),
                legacyRoleKey(roles),
                roles,
                user.getStatus(),
                DesensitizeUtil.maskEmail(email),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getLastLoginAt(),
                user.getLockedUntil());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** 转义 LIKE 通配符，避免用户输入 % / _ 时匹配全表 */
    private String escapeLike(String value) {
        return value.replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }
}
