package com.wxl.backend.service.impl;

import java.time.Duration;

import cn.dev33.satoken.stp.StpUtil;
import com.wxl.backend.common.BusinessException;
import com.wxl.backend.common.ResultCode;
import com.wxl.backend.entity.SysUser;
import com.wxl.backend.mapper.SysUserMapper;
import com.wxl.backend.service.AccountGuard;
import com.wxl.backend.util.RedisUtil;
import org.springframework.stereotype.Component;

@Component
public class AccountGuardImpl implements AccountGuard {

    private static final Duration CACHE_TTL = Duration.ofSeconds(30);
    private static final String KEY_PREFIX = "auth:user:status:";
    private static final int STATUS_NORMAL = 1;

    private final SysUserMapper sysUserMapper;
    private final RedisUtil redisUtil;

    public AccountGuardImpl(SysUserMapper sysUserMapper, RedisUtil redisUtil) {
        this.sysUserMapper = sysUserMapper;
        this.redisUtil = redisUtil;
    }

    @Override
    public void ensureActive(Long userId) {
        String cached = redisUtil.get(KEY_PREFIX + userId);
        Integer status;
        if (cached != null) {
            status = Integer.valueOf(cached);
        } else {
            SysUser user = sysUserMapper.selectById(userId);
            if (user == null) {
                StpUtil.kickout(userId);
                throw new BusinessException(ResultCode.UNAUTHORIZED, "账号不存在或已被删除，请重新登录");
            }
            status = user.getStatus();
            redisUtil.set(KEY_PREFIX + userId, String.valueOf(status), CACHE_TTL);
        }

        if (!Integer.valueOf(STATUS_NORMAL).equals(status)) {
            StpUtil.kickout(userId);
            throw new BusinessException(ResultCode.UNAUTHORIZED, "账号状态异常，请重新登录");
        }
    }

    @Override
    public void evict(Long userId) {
        redisUtil.delete(KEY_PREFIX + userId);
    }
}
