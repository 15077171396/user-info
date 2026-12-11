package com.wxl.backend.service.impl;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;

import com.wxl.backend.common.AuthErrorCode;
import com.wxl.backend.common.BusinessException;
import com.wxl.backend.service.MailService;
import com.wxl.backend.service.VerificationCodeService;
import com.wxl.backend.util.RedisUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class VerificationCodeServiceImpl implements VerificationCodeService {

    private static final Duration CODE_TTL = Duration.ofMinutes(5);
    private static final Duration SEND_INTERVAL = Duration.ofSeconds(60);
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_SEND_PER_IP_PER_HOUR = 20;
    private static final Duration IP_WINDOW = Duration.ofHours(1);

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 校验验证码：命中返回 1，不匹配计数后返回 -1，次数超限删码返回 -3，无码返回 -2 */
    private static final DefaultRedisScript<Long> VERIFY_SCRIPT = new DefaultRedisScript<>(
            "local v = redis.call('GET', KEYS[1]) "
                    + "if not v then return -2 end "
                    + "if v == ARGV[1] then return 1 end "
                    + "local n = redis.call('INCR', KEYS[2]) "
                    + "if n == 1 then redis.call('EXPIRE', KEYS[2], ARGV[2]) end "
                    + "if n > tonumber(ARGV[3]) then "
                    + "  redis.call('DEL', KEYS[1]) "
                    + "  return -3 "
                    + "end "
                    + "return -1",
            Long.class);

    /** 消费验证码：值与期望一致才删除，返回 1 表示本次消费成功 */
    private static final DefaultRedisScript<Long> CONSUME_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then "
                    + "  redis.call('DEL', KEYS[1]) "
                    + "  redis.call('DEL', KEYS[2]) "
                    + "  return 1 "
                    + "end "
                    + "return 0",
            Long.class);

    private final RedisUtil redisUtil;
    private final StringRedisTemplate stringRedisTemplate;
    private final MailService mailService;

    public VerificationCodeServiceImpl(RedisUtil redisUtil,
                                       StringRedisTemplate stringRedisTemplate,
                                       MailService mailService) {
        this.redisUtil = redisUtil;
        this.stringRedisTemplate = stringRedisTemplate;
        this.mailService = mailService;
    }

    @Override
    public void send(String scene, String email, String clientIp, String subject) {
        long ipCount = redisUtil.incrementWithTtl(ipKey(scene, clientIp), IP_WINDOW);
        if (ipCount > MAX_SEND_PER_IP_PER_HOUR) {
            throw new BusinessException(AuthErrorCode.IP_SEND_LIMIT_EXCEEDED);
        }

        String lockKey = lockKey(scene, email);
        if (!redisUtil.setIfAbsent(lockKey, "1", SEND_INTERVAL)) {
            throw new BusinessException(AuthErrorCode.CODE_SEND_TOO_FREQUENT);
        }

        String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        redisUtil.set(codeKey(scene, email), code, CODE_TTL);
        redisUtil.delete(attemptKey(scene, email));

        try {
            mailService.sendCode(email, code, subject);
        } catch (Exception ex) {
            // 发送失败：撤销验证码与发送锁，允许立即重试
            redisUtil.delete(codeKey(scene, email));
            redisUtil.delete(lockKey);
            log.error("发送验证码失败 scene={} email={}", scene, email, ex);
            throw new BusinessException(AuthErrorCode.CODE_SEND_FAILED);
        }
    }

    @Override
    public void verify(String scene, String email, String code) {
        Long result = stringRedisTemplate.execute(
                VERIFY_SCRIPT,
                List.of(codeKey(scene, email), attemptKey(scene, email)),
                code, String.valueOf(CODE_TTL.toSeconds()), String.valueOf(MAX_ATTEMPTS));
        long value = result == null ? -2L : result;
        if (value == 1L) {
            return;
        }
        if (value == -3L) {
            throw new BusinessException(AuthErrorCode.CODE_TOO_MANY_ATTEMPTS);
        }
        throw new BusinessException(AuthErrorCode.CODE_INVALID_OR_EXPIRED);
    }

    @Override
    public boolean consumeIfMatch(String scene, String email, String code) {
        Long result = stringRedisTemplate.execute(
                CONSUME_SCRIPT,
                List.of(codeKey(scene, email), attemptKey(scene, email)),
                code);
        return result != null && result == 1L;
    }

    private String codeKey(String scene, String email) {
        return "auth:code:" + scene + ":" + email;
    }

    private String attemptKey(String scene, String email) {
        return "auth:code:attempt:" + scene + ":" + email;
    }

    private String lockKey(String scene, String email) {
        return "auth:code:lock:" + scene + ":" + email;
    }

    private String ipKey(String scene, String clientIp) {
        return "auth:code:ip:" + scene + ":" + clientIp;
    }
}
