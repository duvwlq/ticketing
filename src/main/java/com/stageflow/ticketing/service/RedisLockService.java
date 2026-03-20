package com.stageflow.ticketing.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RedisLockService {

    private static final Map<String, LocalLockRecord> LOCAL_LOCKS = new ConcurrentHashMap<>();

    @Qualifier("stageFlowRedisTemplate")
    private final ObjectProvider<RedisTemplate<String, String>> redisTemplateProvider;

    @Value("${app.redis-lock.seat-lock-ttl-seconds:30}")
    private long seatLockTtlSeconds = 30;

    public LockHandle acquireSeatLock(Long seatId) {
        RedisTemplate<String, String> redisTemplate = redisTemplateProvider.getIfAvailable();
        String lockKey = buildSeatLockKey(seatId);
        String lockValue = UUID.randomUUID().toString();

        if (redisTemplate != null) {
            Boolean locked = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey, lockValue, Duration.ofSeconds(seatLockTtlSeconds));

            if (!Boolean.TRUE.equals(locked)) {
                return null;
            }

            return new LockHandle(lockKey, lockValue, seatLockTtlSeconds);
        }

        cleanupExpiredLocalLock(lockKey);
        LocalLockRecord existingLock = LOCAL_LOCKS.putIfAbsent(
                lockKey,
                new LocalLockRecord(lockValue, Instant.now().plusSeconds(seatLockTtlSeconds))
        );
        if (existingLock != null) {
            return null;
        }

        return new LockHandle(lockKey, lockValue, seatLockTtlSeconds);
    }

    public void releaseSeatLock(LockHandle lockHandle) {
        if (lockHandle == null) {
            return;
        }

        RedisTemplate<String, String> redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            String currentValue = redisTemplate.opsForValue().get(lockHandle.key());
            if (lockHandle.value().equals(currentValue)) {
                redisTemplate.delete(lockHandle.key());
            }
            return;
        }

        cleanupExpiredLocalLock(lockHandle.key());
        LocalLockRecord currentLock = LOCAL_LOCKS.get(lockHandle.key());
        if (currentLock != null && lockHandle.value().equals(currentLock.value())) {
            LOCAL_LOCKS.remove(lockHandle.key());
        }
    }

    public String buildSeatLockKey(Long seatId) {
        return "seat_lock:" + seatId;
    }

    private void cleanupExpiredLocalLock(String lockKey) {
        LocalLockRecord currentLock = LOCAL_LOCKS.get(lockKey);
        if (currentLock == null) {
            return;
        }

        if (!currentLock.expiresAt().isAfter(Instant.now())) {
            LOCAL_LOCKS.remove(lockKey);
        }
    }

    public record LockHandle(
            String key,
            String value,
            long timeoutSeconds
    ) {
    }

    private record LocalLockRecord(String value, Instant expiresAt) {
    }
}

