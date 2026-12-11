package com.wxl.backend.service;

import java.util.List;

import com.wxl.backend.dto.PageResult;
import com.wxl.backend.dto.UserCreateRequest;
import com.wxl.backend.dto.UserPageQuery;
import com.wxl.backend.dto.UserUpdateRequest;
import com.wxl.backend.dto.UserVO;

/**
 * 后台用户管理服务。
 */
public interface UserService {

    /**
     * 分页查询，支持昵称（模糊）、状态、创建时间区间、用户ID 过滤。
     */
    PageResult<UserVO> page(UserPageQuery query);

    UserVO detail(Long userId);

    /**
     * 新增用户：默认密码 abc123456，邮箱直接标记为已验证。
     */
    UserVO create(UserCreateRequest request);

    /**
     * 编辑用户：只更新传入的字段，null 表示不修改；头像/简介传空串、标签传空数组表示清空。
     */
    UserVO update(Long userId, UserUpdateRequest request);

    /**
     * 批量删除：逻辑删除用户主表，保留认证凭证（该邮箱不可再注册）。
     */
    void batchDelete(List<Long> userIds);
}
