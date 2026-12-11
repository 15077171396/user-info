package com.wxl.backend.service;

/**
 * 邮件发送。未配置账号（本地开发）时降级为日志输出，便于联调。
 */
public interface MailService {

    void sendCode(String email, String code, String subject);
}
