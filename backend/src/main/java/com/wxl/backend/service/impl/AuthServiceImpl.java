package com.wxl.backend.service.impl;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.wxl.backend.common.AuthErrorCode;
import com.wxl.backend.common.BusinessException;
import com.wxl.backend.dto.LoginRequest;
import com.wxl.backend.dto.LoginResponse;
import com.wxl.backend.dto.PermissionVO;
import com.wxl.backend.dto.RegisterRequest;
import com.wxl.backend.dto.RegisterResponse;
import com.wxl.backend.dto.UserInfo;
import com.wxl.backend.entity.SysUser;
import com.wxl.backend.entity.UserAuth;
import com.wxl.backend.mapper.SysUserMapper;
import com.wxl.backend.mapper.UserAuthMapper;
import com.wxl.backend.service.AccountGuard;
import com.wxl.backend.service.AuthService;
import com.wxl.backend.service.PermissionService;
import com.wxl.backend.service.RoleService;
import com.wxl.backend.service.VerificationCodeService;
import com.wxl.backend.util.RedisUtil;
import com.wxl.backend.util.TagJsonUtil;
import com.wxl.backend.util.TransactionUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final String AUTH_TYPE_EMAIL_PASSWORD = "email_password";
    private static final String LOGIN_FAIL_KEY_PREFIX = "auth:login:fail:";
    private static final String SCENE_REGISTER = "register";

    /** 用户状态 */
    private static final int STATUS_NORMAL = 1;
    private static final int STATUS_DISABLED = 2;
    private static final int STATUS_LOCKED = 3;

    /** 连续登录失败次数上限与锁定时长 */
    private static final int MAX_LOGIN_FAILS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final RedisUtil redisUtil;
    private final SysUserMapper sysUserMapper;
    private final UserAuthMapper userAuthMapper;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeService verificationCodeService;
    private final TagJsonUtil tagJsonUtil;
    private final AccountGuard accountGuard;
    private final RoleService roleService;
    private final PermissionService permissionService;

    public AuthServiceImpl(RedisUtil redisUtil,
                           SysUserMapper sysUserMapper,
                           UserAuthMapper userAuthMapper,
                           PasswordEncoder passwordEncoder,
                           VerificationCodeService verificationCodeService,
                           TagJsonUtil tagJsonUtil,
                           AccountGuard accountGuard,
                           RoleService roleService,
                           PermissionService permissionService) {
        this.redisUtil = redisUtil;
        this.sysUserMapper = sysUserMapper;
        this.userAuthMapper = userAuthMapper;
        this.passwordEncoder = passwordEncoder;
        this.verificationCodeService = verificationCodeService;
        this.tagJsonUtil = tagJsonUtil;
        this.accountGuard = accountGuard;
        this.roleService = roleService;
        this.permissionService = permissionService;
    }

    @Override
    public void sendRegisterCode(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        verificationCodeService.send(SCENE_REGISTER, email, clientIp, "【user-info】注册验证码");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RegisterResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());

        verificationCodeService.verify(SCENE_REGISTER, email, request.code());

        if (isEmailRegistered(email)) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        // 事务提交后再作废验证码，避免回滚时白白消耗；并发下由 Lua 保证只有一次成功
        String code = request.code();
        TransactionUtils.afterCommit(() -> {
            if (!verificationCodeService.consumeIfMatch(SCENE_REGISTER, email, code)) {
                log.warn("注册验证码已被并发消费 email={}", email);
            }
        });

        SysUser user = new SysUser();
        user.setNickname(buildNickname(email));
        user.setStatus(1);
        user.setIsDeleted(0);
        sysUserMapper.insert(user);

        UserAuth auth = new UserAuth();
        auth.setUserId(user.getUserId());
        auth.setAuthType(AUTH_TYPE_EMAIL_PASSWORD);
        auth.setAuthValue(email);
        auth.setPassword(passwordEncoder.encode(request.password()));
        auth.setVerified(1);
        try {
            userAuthMapper.insert(auth);
        } catch (DuplicateKeyException ex) {
            // 并发注册同一邮箱时唯一键兜底
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        log.info("注册成功 userId={} email={}", user.getUserId(), email);
        roleService.assignDefaultUserRole(user.getUserId());
        return new RegisterResponse(user.getUserId(), user.getNickname(), email);
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        UserAuth auth = userAuthMapper.selectOne(new LambdaQueryWrapper<UserAuth>()
                .eq(UserAuth::getAuthType, AUTH_TYPE_EMAIL_PASSWORD)
                .eq(UserAuth::getAuthValue, email));
        // 邮箱不存在与密码错误返回同一提示，避免账号枚举
        if (auth == null || auth.getPassword() == null) {
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }
        if (!Integer.valueOf(1).equals(auth.getVerified())) {
            throw new BusinessException(AuthErrorCode.EMAIL_NOT_VERIFIED);
        }

        SysUser user = sysUserMapper.selectById(auth.getUserId());
        if (user == null) {
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }

        LocalDateTime now = LocalDateTime.now();
        if (Integer.valueOf(STATUS_DISABLED).equals(user.getStatus())) {
            throw new BusinessException(AuthErrorCode.ACCOUNT_DISABLED);
        }
        if (Integer.valueOf(STATUS_LOCKED).equals(user.getStatus())) {
            if (user.getLockedUntil() == null || user.getLockedUntil().isAfter(now)) {
                throw new BusinessException(AuthErrorCode.ACCOUNT_LOCKED, lockMessage(user.getLockedUntil(), now));
            }
            // 锁定已到期，恢复为正常状态
            updateStatus(user.getUserId(), STATUS_NORMAL, null);
        }

        if (!passwordEncoder.matches(request.password(), auth.getPassword())) {
            String failKey = LOGIN_FAIL_KEY_PREFIX + email;
            long fails = redisUtil.incrementWithTtl(failKey, LOCK_DURATION);
            if (fails >= MAX_LOGIN_FAILS) {
                updateStatus(user.getUserId(), STATUS_LOCKED, now.plus(LOCK_DURATION));
                redisUtil.delete(failKey);
                log.warn("账号锁定 userId={} email={}", user.getUserId(), email);
                throw new BusinessException(AuthErrorCode.ACCOUNT_LOCKED, "密码错误次数过多，账号已锁定 15 分钟");
            }
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED,
                    "邮箱或密码错误，还可尝试 " + (MAX_LOGIN_FAILS - fails) + " 次");
        }

        redisUtil.delete(LOGIN_FAIL_KEY_PREFIX + email);

        SysUser update = new SysUser();
        update.setUserId(user.getUserId());
        update.setLastLoginAt(now);
        sysUserMapper.updateById(update);

        StpUtil.login(user.getUserId());
        accountGuard.evict(user.getUserId());
        log.info("登录成功 userId={} email={}", user.getUserId(), email);

        return new LoginResponse(
                StpUtil.getTokenName(),
                StpUtil.getTokenValue(),
                StpUtil.getTokenTimeout(),
                toUserInfo(user, email));
    }

    @Override
    public void logout() {
        StpUtil.logout();
    }

    @Override
    public List<String> currentPermissions() {
        return permissionService.permissionCodesOfUser(StpUtil.getLoginIdAsLong());
    }

    @Override
    public List<PermissionVO> currentMenus() {
        return permissionService.menuTreeOfUser(StpUtil.getLoginIdAsLong());
    }

    @Override
    public UserInfo currentUser() {
        Long userId = StpUtil.getLoginIdAsLong();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED, "用户不存在");
        }
        UserAuth auth = userAuthMapper.selectOne(new LambdaQueryWrapper<UserAuth>()
                .eq(UserAuth::getUserId, userId)
                .eq(UserAuth::getAuthType, AUTH_TYPE_EMAIL_PASSWORD));
        String email = auth == null ? null : auth.getAuthValue();
        return toUserInfo(user, email);
    }

    private UserInfo toUserInfo(SysUser user, String email) {
        List<String> roles = roleService.roleKeysOfUser(user.getUserId());
        String legacyRole = roles.contains("admin") ? "admin" : "user";
        return new UserInfo(
                user.getUserId(),
                user.getNickname(),
                user.getAvatar(),
                user.getBio(),
                user.getGender(),
                user.getBirthday(),
                tagJsonUtil.fromJson(user.getTags()),
                legacyRole,
                roles,
                email);
    }

    private void updateStatus(Long userId, int status, LocalDateTime lockedUntil) {
        SysUser update = new SysUser();
        sysUserMapper.update(update, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .set(SysUser::getStatus, status)
                .set(SysUser::getLockedUntil, lockedUntil));
    }

    private String lockMessage(LocalDateTime lockedUntil, LocalDateTime now) {
        if (lockedUntil == null) {
            return AuthErrorCode.ACCOUNT_LOCKED.getMessage();
        }
        long minutes = Math.max(1, Duration.between(now, lockedUntil).toMinutes());
        return "账号已被锁定，请 " + minutes + " 分钟后重试";
    }

    private boolean isEmailRegistered(String email) {
        Long count = userAuthMapper.selectCount(new LambdaQueryWrapper<UserAuth>()
                .eq(UserAuth::getAuthType, AUTH_TYPE_EMAIL_PASSWORD)
                .eq(UserAuth::getAuthValue, email));
        return count != null && count > 0;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String buildNickname(String email) {
        String prefix = email.substring(0, email.indexOf('@'));
        return prefix.length() > 64 ? prefix.substring(0, 64) : prefix;
    }
}
