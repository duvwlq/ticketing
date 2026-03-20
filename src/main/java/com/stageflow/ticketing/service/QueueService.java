package com.stageflow.ticketing.service;

import com.stageflow.ticketing.dto.QueueEnterResponse;
import com.stageflow.ticketing.dto.QueueJoinResponse;
import com.stageflow.ticketing.dto.QueuePositionResponse;
import com.stageflow.ticketing.queue.LocalQueueStore;
import com.stageflow.ticketing.queue.QueueToken;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class QueueService {

    private static final long DEFAULT_WAIT_SECONDS_PER_PERSON = 3L;

    @Qualifier("stageFlowRedisTemplate")
    private final ObjectProvider<RedisTemplate<String, String>> redisTemplateProvider;

    @Value("${app.queue.entered-ttl-minutes:5}")
    private long enteredTtlMinutes = 5;

    public QueueJoinResponse joinQueue(Long eventId, Long userId) {
        RedisTemplate<String, String> redisTemplate = redisTemplateProvider.getIfAvailable();
        String queueKey = buildQueueKey(eventId);
        String userQueueKey = buildUserQueueKey(eventId, userId);

        String existingToken = redisTemplate != null
                ? redisTemplate.opsForValue().get(userQueueKey)
                : LocalQueueStore.getUserQueueToken(eventId, userId);
        if (existingToken != null) {
            Long existingRank = redisTemplate != null
                    ? redisTemplate.opsForZSet().rank(queueKey, existingToken)
                    : LocalQueueStore.getQueueRank(eventId, existingToken);
            if (existingRank != null) {
                return new QueueJoinResponse(existingToken, userId, eventId, existingRank + 1);
            }

            if (redisTemplate != null) {
                redisTemplate.delete(userQueueKey);
                redisTemplate.delete(buildQueueMemberKey(eventId, existingToken));
            } else {
                LocalQueueStore.deleteUserQueueToken(eventId, userId);
                LocalQueueStore.deleteQueueMember(eventId, existingToken);
            }
        }

        String queueToken = UUID.randomUUID().toString();
        long score = System.currentTimeMillis();

        if (redisTemplate != null) {
            redisTemplate.opsForZSet().add(queueKey, queueToken, score);
            redisTemplate.opsForValue().set(userQueueKey, queueToken);
            redisTemplate.opsForValue().set(buildQueueMemberKey(eventId, queueToken), String.valueOf(userId));
        } else {
            LocalQueueStore.addToQueue(eventId, queueToken, score);
            LocalQueueStore.saveUserQueueToken(eventId, userId, queueToken);
            LocalQueueStore.saveQueueMember(eventId, queueToken, userId);
        }

        Long rank = redisTemplate != null
                ? redisTemplate.opsForZSet().rank(queueKey, queueToken)
                : LocalQueueStore.getQueueRank(eventId, queueToken);
        long position = rank == null ? 0L : rank + 1;

        return new QueueJoinResponse(queueToken, userId, eventId, position);
    }

    public QueuePositionResponse getPosition(Long eventId, String queueToken) {
        RedisTemplate<String, String> redisTemplate = redisTemplateProvider.getIfAvailable();
        String queueKey = buildQueueKey(eventId);
        Long rank = redisTemplate != null
                ? redisTemplate.opsForZSet().rank(queueKey, queueToken)
                : LocalQueueStore.getQueueRank(eventId, queueToken);

        if (rank == null) {
            return new QueuePositionResponse(queueToken, eventId, -1L, 0L);
        }

        long position = rank + 1;
        long estimatedWaitSeconds = rank * DEFAULT_WAIT_SECONDS_PER_PERSON;

        return new QueuePositionResponse(queueToken, eventId, position, estimatedWaitSeconds);
    }

    public List<QueueEnterResponse> allowNextUsers(Long eventId, long count) {
        RedisTemplate<String, String> redisTemplate = redisTemplateProvider.getIfAvailable();
        String queueKey = buildQueueKey(eventId);
        Set<String> waitingTokens = redisTemplate != null
                ? redisTemplate.opsForZSet().range(queueKey, 0, count - 1)
                : LocalQueueStore.getWaitingTokens(eventId, count);

        List<QueueEnterResponse> responses = new ArrayList<>();
        if (waitingTokens == null || waitingTokens.isEmpty()) {
            return responses;
        }

        Duration entryTtl = Duration.ofMinutes(enteredTtlMinutes);
        long expiresInSeconds = entryTtl.toSeconds();

        for (String waitingToken : waitingTokens) {
            Long userId = redisTemplate != null
                    ? parseUserId(redisTemplate.opsForValue().get(buildQueueMemberKey(eventId, waitingToken)))
                    : LocalQueueStore.getQueueMember(eventId, waitingToken);
            if (userId == null) {
                if (redisTemplate != null) {
                    redisTemplate.opsForZSet().remove(queueKey, waitingToken);
                } else {
                    LocalQueueStore.removeFromQueue(eventId, waitingToken);
                }
                continue;
            }

            String entryTokenValue = UUID.randomUUID().toString();
            QueueToken entryToken = new QueueToken(
                    eventId,
                    userId,
                    entryTokenValue,
                    LocalDateTime.now().plus(entryTtl)
            );

            if (redisTemplate != null) {
                redisTemplate.opsForZSet().remove(queueKey, waitingToken);
                redisTemplate.delete(buildUserQueueKey(eventId, userId));
                redisTemplate.delete(buildQueueMemberKey(eventId, waitingToken));
                redisTemplate.opsForValue().set(
                        buildEnterKey(eventId, entryToken.token()),
                        serialize(entryToken),
                        entryTtl
                );
            } else {
                LocalQueueStore.removeFromQueue(eventId, waitingToken);
                LocalQueueStore.deleteUserQueueToken(eventId, userId);
                LocalQueueStore.deleteQueueMember(eventId, waitingToken);
                LocalQueueStore.saveEntryToken(entryToken, entryTtl);
            }

            responses.add(new QueueEnterResponse(
                    entryToken.token(),
                    eventId,
                    true,
                    expiresInSeconds
            ));
        }

        return responses;
    }

    public QueueEnterResponse canEnter(Long eventId, String queueToken) {
        RedisTemplate<String, String> redisTemplate = redisTemplateProvider.getIfAvailable();
        boolean allowed;
        long expiresInSeconds;

        if (redisTemplate != null) {
            String enterKey = buildEnterKey(eventId, queueToken);
            allowed = Boolean.TRUE.equals(redisTemplate.hasKey(enterKey));
            Long ttl = redisTemplate.getExpire(enterKey);
            expiresInSeconds = ttl == null || ttl < 0 ? 0L : ttl;
        } else {
            allowed = LocalQueueStore.hasEntryToken(eventId, queueToken);
            expiresInSeconds = LocalQueueStore.getEntryTokenTtlSeconds(eventId, queueToken);
        }

        return new QueueEnterResponse(queueToken, eventId, allowed, expiresInSeconds);
    }

    private Long parseUserId(String userIdValue) {
        return userIdValue == null ? null : Long.parseLong(userIdValue);
    }

    private String serialize(QueueToken queueToken) {
        return queueToken.eventId()
                + ":" + queueToken.userId()
                + ":" + queueToken.token()
                + ":" + queueToken.expiresAt();
    }

    private String buildQueueKey(Long eventId) {
        return "ticket_queue:" + eventId;
    }

    private String buildUserQueueKey(Long eventId, Long userId) {
        return "ticket_queue:user:" + eventId + ":" + userId;
    }

    private String buildQueueMemberKey(Long eventId, String queueToken) {
        return "ticket_queue:member:" + eventId + ":" + queueToken;
    }

    private String buildEnterKey(Long eventId, String queueToken) {
        return "ticket_queue:enter:" + eventId + ":" + queueToken;
    }
}

