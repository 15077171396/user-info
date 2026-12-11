package com.wxl.backend.controller;

import com.wxl.backend.common.Result;
import com.wxl.backend.dto.ChangeEmailRequest;
import com.wxl.backend.dto.ChangePasswordRequest;
import com.wxl.backend.dto.SendCodeRequest;
import com.wxl.backend.dto.UpdateNicknameRequest;
import com.wxl.backend.dto.UpdateProfileInfoRequest;
import com.wxl.backend.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "个人中心", description = "当前登录用户的资料维护")
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Operation(summary = "上传头像", description = "multipart 字段名 file，支持 jpg/jpeg/png/gif/webp，最大 2MB")
    @PostMapping("/avatar")
    public Result<String> uploadAvatar(@RequestParam(value = "file", required = false) MultipartFile file) {
        return Result.success(profileService.uploadAvatar(file));
    }

    @Operation(summary = "修改密码", description = "成功后该账号所有端下线，需重新登录")
    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        profileService.changePassword(request);
        return Result.success();
    }

    @Operation(summary = "编辑昵称")
    @PutMapping("/nickname")
    public Result<Void> updateNickname(@Valid @RequestBody UpdateNicknameRequest request) {
        profileService.updateNickname(request.nickname());
        return Result.success();
    }

    @Operation(summary = "编辑个人资料", description = "简介、性别、生日、标签；角色不可自行修改")
    @PutMapping("/info")
    public Result<Void> updateInfo(@Valid @RequestBody UpdateProfileInfoRequest request) {
        profileService.updateInfo(request);
        return Result.success();
    }

    @Operation(summary = "发送更换邮箱验证码", description = "验证码发送到新邮箱，同邮箱 60 秒限发")
    @PostMapping("/email/code")
    public Result<Void> sendChangeEmailCode(@Valid @RequestBody SendCodeRequest request,
                                            HttpServletRequest httpRequest) {
        profileService.sendChangeEmailCode(request.email(), httpRequest.getRemoteAddr());
        return Result.success();
    }

    @Operation(summary = "更换邮箱", description = "校验新邮箱验证码后更新登录邮箱")
    @PutMapping("/email")
    public Result<Void> changeEmail(@Valid @RequestBody ChangeEmailRequest request) {
        profileService.changeEmail(request);
        return Result.success();
    }
}
