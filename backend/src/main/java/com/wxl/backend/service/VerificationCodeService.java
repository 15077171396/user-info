package com.wxl.backend.service;

/**
 * 邮箱验证码的发送与校验，按 scene 隔离不同业务（注册、更换邮箱等）。
 * 规则：6 位数字，5 分钟有效，同邮箱 60 秒限发，单个验证码最多校验 5 次，单 IP 每小时 20 次。
 * 校验与消费都用 Lua 原子执行，避免并发下同一验证码被重复使用。
 */
public interface VerificationCodeService {

    void send(String scene, String email, String clientIp, String subject);

    /**
     * 校验验证码，不消耗。并发下由 {@link #consumeIfMatch} 保证只有一个请求能消费成功。
     */
    void verify(String scene, String email, String code);

    /**
     * 原子消费验证码：只有当前值仍等于传入的 code 才删除，返回是否消费成功。
     * 业务成功后（事务提交后）调用，防止同一验证码被并发使用。
     */
    boolean consumeIfMatch(String scene, String email, String code);
}
