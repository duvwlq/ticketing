package com.stageflow.ticketing.service;

import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RedisLockService {

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${app.redis-lock.seat-lock-ttl-seconds:30}")
    private long seatLockTtlSeconds;

    public LockHandle acquireSeatLock(Long seatId) {
        String lockKey = buildSeatLockKey(seatId);
        String lockValue = UUID.randomUUID().toString();

        Boolean locked = redisTemplate.opsForValue()
                .setIfAbsent(lockKey, lockValue, Duration.ofSeconds(seatLockTtlSeconds));

        if (!Boolean.TRUE.equals(locked)) {
            return null;
        }

        return new LockHandle(lockKey, lockValue, seatLockTtlSeconds);
    }

    public void releaseSeatLock(LockHandle lockHandle) {
        if (lockHandle == null) {
            return;
        }

        String currentValue = redisTemplate.opsForValue().get(lockHandle.key());
        if (lockHandle.value().equals(currentValue)) {
            redisTemplate.delete(lockHandle.key());
        }
    }

    public String buildSeatLockKey(Long seatId) {
        return "seat_lock:" + seatId;
    }

    public record LockHandle(
            String key,
            String value,
            long timeoutSeconds
    ) {
    }
}
