package com.wxl.backend.util;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Redis 操作封装。
 * 统一使用 StringRedisTemplate，避免 JSON / 字符串序列化器混用；
 * 计数器用 Lua 保证「自增 + 首次设置 TTL」原子完成，不会产生永不过期的 key。
 */
@Component
public class RedisUtil {

    private static final DefaultRedisScript<Long> INCR_WITH_TTL_SCRIPT = new DefaultRedisScript<>(
            "local n = redis.call('INCR', KEYS[1]) "
                    + "if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "return n",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    public RedisUtil(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /** 写入且不过期 */
    public void set(String key, String value) {
        stringRedisTemplate.opsForValue().set(key, value);
    }

    /** 写入并设置过期时间 */
    public void set(String key, String value, Duration ttl) {
        stringRedisTemplate.opsForValue().set(key, value, ttl);
    }

    /** key 不存在时写入（原子），用于防重复提交 / 发送频率限制 */
    public boolean setIfAbsent(String key, String value, Duration ttl) {
        return Boolean.TRUE.equals(stringRedisTemplate.opsForValue().setIfAbsent(key, value, ttl));
    }

    public String get(String key) {
        return stringRedisTemplate.opsForValue().get(key);
    }

    public boolean delete(String key) {
        return Boolean.TRUE.equals(stringRedisTemplate.delete(key));
    }

    /** 批量删除，返回实际删除数量 */
    public long delete(Collection<String> keys) {
        Long count = stringRedisTemplate.delete(keys);
        return count == null ? 0L : count;
    }

    public boolean hasKey(String key) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(key));
    }

    /** 重新设置过期时间 */
    public boolean expire(String key, Duration ttl) {
        return Boolean.TRUE.equals(stringRedisTemplate.expire(key, ttl));
    }

    /** 剩余存活秒数：-1 永不过期，-2 key 不存在 */
    public long getExpire(String key) {
        Long seconds = stringRedisTemplate.getExpire(key);
        return seconds == null ? -2L : seconds;
    }

    /** 原子自增，返回自增后的值；key 不存在时从 0 开始 */
    public long increment(String key, long delta) {
        Long value = stringRedisTemplate.opsForValue().increment(key, delta);
        return value == null ? 0L : value;
    }

    /**
     * 固定窗口计数：自增并在首次创建时设置 TTL，Lua 保证原子性。
     */
    public long incrementWithTtl(String key, Duration ttl) {
        Long value = stringRedisTemplate.execute(
                INCR_WITH_TTL_SCRIPT, List.of(key), String.valueOf(ttl.toSeconds()));
        return value == null ? 0L : value;
    }
}
