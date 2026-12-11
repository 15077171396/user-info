package com.wxl.backend.service;

import java.util.List;

import com.wxl.backend.dto.LoginRequest;
import com.wxl.backend.dto.LoginResponse;
import com.wxl.backend.dto.PermissionVO;
import com.wxl.backend.dto.RegisterRequest;
import com.wxl.backend.dto.RegisterResponse;
import com.wxl.backend.dto.UserInfo;

/**
 * 认证服务：注册、登录、退出与当前用户信息。
 */
public interface AuthService {

    /**
     * 发送注册验证码：单 IP 每小时 20 次，同邮箱 60 秒一次，验证码 5 分钟有效。
     */
    void sendRegisterCode(String rawEmail, String clientIp);

    /**
     * 校验验证码并注册。用户主表与凭证表在同一事务内写入。
     */
    RegisterResponse register(RegisterRequest request);

    /**
     * 邮箱密码登录。连续失败 5 次锁定 15 分钟。
     */
    LoginResponse login(LoginRequest request);

    void logout();

    /**
     * 当前登录用户信息。
     */
    UserInfo currentUser();

    /**
     * 当前登录用户的权限标识列表。
     */
    List<String> currentPermissions();

    /**
     * 当前登录用户可见的菜单树。
     */
    List<PermissionVO> currentMenus();
}
