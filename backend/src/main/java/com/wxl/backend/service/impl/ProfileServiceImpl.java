package com.wxl.backend.service.impl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.wxl.backend.common.AuthErrorCode;
import com.wxl.backend.common.BusinessException;
import com.wxl.backend.common.ProfileErrorCode;
import com.wxl.backend.common.UserErrorCode;
import com.wxl.backend.dto.ChangeEmailRequest;
import com.wxl.backend.dto.ChangePasswordRequest;
import com.wxl.backend.dto.UpdateProfileInfoRequest;
import com.wxl.backend.entity.SysUser;
import com.wxl.backend.entity.UserAuth;
import com.wxl.backend.mapper.SysUserMapper;
import com.wxl.backend.mapper.UserAuthMapper;
import com.wxl.backend.service.ProfileService;
import com.wxl.backend.service.VerificationCodeService;
import com.wxl.backend.util.TagJsonUtil;
import com.wxl.backend.util.TransactionUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class ProfileServiceImpl implements ProfileService {

    private static final String AUTH_TYPE_EMAIL_PASSWORD = "email_password";
    private static final String SCENE_CHANGE_EMAIL = "change-email";
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final long MAX_AVATAR_SIZE = 2L * 1024 * 1024;
    private static final DateTimeFormatter DATE_DIR_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM");

    private final SysUserMapper sysUserMapper;
    private final UserAuthMapper userAuthMapper;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeService verificationCodeService;
    private final TagJsonUtil tagJsonUtil;
    private final String avatarDir;

    public ProfileServiceImpl(SysUserMapper sysUserMapper,
                              UserAuthMapper userAuthMapper,
                              PasswordEncoder passwordEncoder,
                              VerificationCodeService verificationCodeService,
                              TagJsonUtil tagJsonUtil,
                              @Value("${app.upload.avatar-dir}") String avatarDir) {
        this.sysUserMapper = sysUserMapper;
        this.userAuthMapper = userAuthMapper;
        this.passwordEncoder = passwordEncoder;
        this.verificationCodeService = verificationCodeService;
        this.tagJsonUtil = tagJsonUtil;
        this.avatarDir = avatarDir;
    }

    @Override
    public String uploadAvatar(MultipartFile file) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ProfileErrorCode.AVATAR_EMPTY);
        }
        if (file.getSize() > MAX_AVATAR_SIZE) {
            throw new BusinessException(ProfileErrorCode.AVATAR_TOO_LARGE);
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new BusinessException(ProfileErrorCode.AVATAR_TYPE_UNSUPPORTED);
        }
        String extension = extensionOf(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(ProfileErrorCode.AVATAR_TYPE_UNSUPPORTED);
        }

        String relativePath = LocalDate.now().format(DATE_DIR_FORMATTER) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path base = Paths.get(avatarDir).toAbsolutePath().normalize();
        Path target = base.resolve(relativePath).normalize();
        if (!target.startsWith(base)) {
            throw new BusinessException(ProfileErrorCode.AVATAR_TYPE_UNSUPPORTED);
        }

        SysUser current = sysUserMapper.selectById(userId);
        String oldAvatar = current == null ? null : current.getAvatar();

        // 先写临时文件再改名，避免留下半截文件；DB 更新失败时删除新文件
        Path temp = null;
        try {
            Files.createDirectories(target.getParent());
            temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            Files.copy(file.getInputStream(), temp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            deleteQuietly(temp);
            log.error("保存头像失败 userId={}", userId, ex);
            throw new BusinessException(ProfileErrorCode.AVATAR_UPLOAD_FAILED);
        }

        String url = "/files/avatar/" + relativePath;
        try {
            SysUser update = new SysUser();
            update.setUserId(userId);
            update.setAvatar(url);
            sysUserMapper.updateById(update);
        } catch (RuntimeException ex) {
            deleteQuietly(target);
            throw ex;
        }

        deleteOldAvatar(base, oldAvatar);
        log.info("上传头像成功 userId={} url={}", userId, url);
        return url;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(ChangePasswordRequest request) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new BusinessException(AuthErrorCode.PASSWORD_NOT_MATCH);
        }

        UserAuth auth = requireEmailAuth(userId);
        if (!passwordEncoder.matches(request.oldPassword(), auth.getPassword())) {
            throw new BusinessException(AuthErrorCode.PASSWORD_INCORRECT);
        }

        UserAuth update = new UserAuth();
        update.setUserAuthId(auth.getUserAuthId());
        update.setPassword(passwordEncoder.encode(request.newPassword()));
        userAuthMapper.updateById(update);

        // 事务提交后再下线，避免回滚后会话已被清空
        TransactionUtils.afterCommit(() -> StpUtil.logout(userId));
        log.info("修改密码成功，将在提交后下线全部会话 userId={}", userId);
    }

    @Override
    public void updateNickname(String nickname) {
        Long userId = StpUtil.getLoginIdAsLong();
        SysUser update = new SysUser();
        update.setUserId(userId);
        update.setNickname(nickname.trim());
        sysUserMapper.updateById(update);
    }

    @Override
    public void updateInfo(UpdateProfileInfoRequest request) {
        Long userId = StpUtil.getLoginIdAsLong();
        LambdaUpdateWrapper<SysUser> wrapper = new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, userId);
        if (request.bio() != null) {
            wrapper.set(SysUser::getBio, request.bio().isBlank() ? null : request.bio());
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
    }

    @Override
    public void sendChangeEmailCode(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        if (isEmailUsed(email)) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }
        verificationCodeService.send(SCENE_CHANGE_EMAIL, email, clientIp, "【user-info】更换邮箱验证码");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeEmail(ChangeEmailRequest request) {
        Long userId = StpUtil.getLoginIdAsLong();
        String email = normalizeEmail(request.email());

        verificationCodeService.verify(SCENE_CHANGE_EMAIL, email, request.code());
        if (isEmailUsed(email)) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        UserAuth auth = requireEmailAuth(userId);
        UserAuth update = new UserAuth();
        update.setUserAuthId(auth.getUserAuthId());
        update.setAuthValue(email);
        try {
            userAuthMapper.updateById(update);
        } catch (DuplicateKeyException ex) {
            // 并发占用同一邮箱时唯一键兜底
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        // 提交后原子消费验证码，防止同一码被并发复用
        String code = request.code();
        TransactionUtils.afterCommit(() -> {
            if (!verificationCodeService.consumeIfMatch(SCENE_CHANGE_EMAIL, email, code)) {
                log.warn("更换邮箱验证码已被并发消费 userId={}", userId);
            }
        });
        log.info("更换邮箱成功 userId={}", userId);
    }

    private UserAuth requireEmailAuth(Long userId) {
        UserAuth auth = userAuthMapper.selectOne(new LambdaQueryWrapper<UserAuth>()
                .eq(UserAuth::getUserId, userId)
                .eq(UserAuth::getAuthType, AUTH_TYPE_EMAIL_PASSWORD));
        if (auth == null) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }
        return auth;
    }

    private boolean isEmailUsed(String email) {
        Long count = userAuthMapper.selectCount(new LambdaQueryWrapper<UserAuth>()
                .eq(UserAuth::getAuthValue, email));
        return count != null && count > 0;
    }

    private String extensionOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 删除旧的本地头像文件；外部 URL 不动。
     */
    private void deleteOldAvatar(Path base, String oldAvatar) {
        String prefix = "/files/avatar/";
        if (oldAvatar == null || !oldAvatar.startsWith(prefix)) {
            return;
        }
        Path old = base.resolve(oldAvatar.substring(prefix.length())).normalize();
        if (old.startsWith(base)) {
            deleteQuietly(old);
        }
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("删除文件失败 path={}", path, ex);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
