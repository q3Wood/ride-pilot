package com.ridepilot.backend.utils;

import com.ridepilot.backend.common.RedisConstants;
import com.ridepilot.backend.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * 通用 Redis 高并发缓存助手（防穿透 + 防击穿互斥锁 + 防雪崩随机TTL + 延迟双删）
 */
@Component
@RequiredArgsConstructor
public class RedisCacheHelper {

    private final StringRedisTemplate stringRedisTemplate;
    private final JsonMapper jsonMapper;

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;

    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("lua/unlock.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }

    /**
     * 带缓存三兄弟防护的通用查询
     *
     * @param keyPrefix      缓存 Key 前缀
     * @param lockPrefix     分布式锁 Key 前缀
     * @param id             业务 ID
     * @param type           返回值类型
     * @param dbFallback     缓存未命中时的查库回调 (如 id -> mapper.selectById(id))
     * @param baseTtlSeconds 基础过期时间（秒）
     * @return 查询结果（不存在返回 null）
     */
    public <R, ID> R queryWithMutex(
            String keyPrefix,
            String lockPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            long baseTtlSeconds) {
        return queryWithMutex(keyPrefix, lockPrefix, id, type, dbFallback, baseTtlSeconds, 0);
    }

    private <R, ID> R queryWithMutex(
            String keyPrefix,
            String lockPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            long baseTtlSeconds,
            int retryCount) {

        String cacheKey = keyPrefix + id;
        String cached = stringRedisTemplate.opsForValue().get(cacheKey);

        // 1. 命中空值占位符 -> 防穿透直接返回 null
        if (RedisConstants.CACHE_NULL_VALUE.equals(cached)) {
            return null;
        }
        // 2. 命中真实缓存 -> 反序列化返回
        if (StringUtils.hasText(cached)) {
            return jsonMapper.readValue(cached, type);
        }

        // 3. 未命中 -> 抢分布式互斥锁重建缓存（防击穿）
        String lockKey = lockPrefix + id;
        String lockToken = UUID.randomUUID().toString();
        Boolean locked = stringRedisTemplate.opsForValue()
                .setIfAbsent(lockKey, lockToken, Duration.ofSeconds(10));

        if (!Boolean.TRUE.equals(locked)) {
            if (retryCount >= 5) {
                throw new BusinessException("系统繁忙，请稍后再试");
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return queryWithMutex(keyPrefix, lockPrefix, id, type, dbFallback, baseTtlSeconds, retryCount + 1);
        }

        try {
            // 4. Double-Check：拿到锁后再查一遍缓存
            String doubleCheck = stringRedisTemplate.opsForValue().get(cacheKey);
            if (RedisConstants.CACHE_NULL_VALUE.equals(doubleCheck)) {
                return null;
            }
            if (StringUtils.hasText(doubleCheck)) {
                return jsonMapper.readValue(doubleCheck, type);
            }

            // 5. 真正回源查数据库
            R result = dbFallback.apply(id);
            if (result == null) {
                stringRedisTemplate.opsForValue().set(
                        cacheKey,
                        RedisConstants.CACHE_NULL_VALUE,
                        Duration.ofSeconds(RedisConstants.ORDER_NULL_TTL_SECONDS)
                );
                return null;
            }

            // 6. 加随机抖动 TTL 回写缓存（防雪崩）
            long jitter = ThreadLocalRandom.current().nextLong(0, 121);
            Duration ttl = Duration.ofSeconds(baseTtlSeconds + jitter);
            stringRedisTemplate.opsForValue().set(cacheKey, jsonMapper.writeValueAsString(result), ttl);
            return result;
        } finally {
            // 7. Lua 校验 UUID 安全释放锁
            stringRedisTemplate.execute(UNLOCK_SCRIPT, List.of(lockKey), lockToken);
        }
    }

    /**
     * 先删缓存 + 延迟双删（配合“先更库、再删缓存”保障一致性）
     */
    public void evictWithDoubleDelete(String key) {
        stringRedisTemplate.delete(key);
        CompletableFuture.runAsync(
                () -> stringRedisTemplate.delete(key),
                CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS)
        );
    }
}
