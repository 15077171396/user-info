package com.wxl.backend.service.impl;

import com.wxl.backend.service.MailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class MailServiceImpl implements MailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String username;

    public MailServiceImpl(ObjectProvider<JavaMailSender> mailSenderProvider,
                           @Value("${spring.mail.username:}") String username) {
        this.mailSenderProvider = mailSenderProvider;
        this.username = username;
    }

    @Override
    public void sendCode(String email, String code, String subject) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || !StringUtils.hasText(username)) {
            log.warn("[邮件未配置] 验证码 email={} code={} subject={}", email, code, subject);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(username);
        message.setTo(email);
        message.setSubject(subject);
        message.setText("您的验证码是：" + code + "，5 分钟内有效。若非本人操作请忽略本邮件。");
        mailSender.send(message);
    }
}
