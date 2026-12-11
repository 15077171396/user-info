package com.wxl.backend.service;

/**
 * 请求级账号状态校验：token 仍有效但账号已被禁用/锁定/删除时，立即踢出。
 * 状态缓存 30 秒，避免每个请求都查库；状态变更时由业务方调用 {@link #evict} 清除缓存。
 */
public interface AccountGuard {

    void ensureActive(Long userId);

    /**
     * 账号状态变更后调用，使下一次请求重新读库。
     */
    void evict(Long userId);
}
