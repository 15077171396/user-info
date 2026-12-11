package com.wxl.backend.service;

import com.wxl.backend.dto.ChangeEmailRequest;
import com.wxl.backend.dto.ChangePasswordRequest;
import com.wxl.backend.dto.UpdateProfileInfoRequest;
import org.springframework.web.multipart.MultipartFile;

/**
 * 个人中心服务：当前登录用户的资料维护。
 */
public interface ProfileService {

    /**
     * 上传头像：按 yyyy/MM 分目录，文件名用 UUID，返回可访问的相对地址。
     */
    String uploadAvatar(MultipartFile file);

    /**
     * 修改密码：校验原密码与确认密码，成功后该账号所有端下线。
     */
    void changePassword(ChangePasswordRequest request);

    void updateNickname(String nickname);

    /**
     * 编辑个人资料：只更新传入的字段，null 表示不修改；
     * 简介/标签传空字符串或空数组表示清空。
     */
    void updateInfo(UpdateProfileInfoRequest request);

    /**
     * 更换邮箱第一步：向新邮箱发送验证码。
     */
    void sendChangeEmailCode(String rawEmail, String clientIp);

    /**
     * 更换邮箱第二步：校验验证码并更新凭证邮箱。
     */
    void changeEmail(ChangeEmailRequest request);
}
