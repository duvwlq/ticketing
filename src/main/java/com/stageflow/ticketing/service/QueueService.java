package com.stageflow.ticketing.service;

import com.stageflow.ticketing.dto.QueueEnterResponse;
import com.stageflow.ticketing.dto.QueueJoinResponse;
import com.stageflow.ticketing.dto.QueuePositionResponse;
import com.stageflow.ticketing.queue.QueueToken;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class QueueService {

    private static final long DEFAULT_ENTER_TTL_SECONDS = 300L;
    private static final long DEFAULT_WAIT_SECONDS_PER_PERSON = 3L;

    private final RedisTemplate<String, String> redisTemplate;

    public QueueJoinResponse joinQueue(Long eventId, Long userId) {
        String queueKey = buildQueueKey(eventId);
        String userQueueKey = buildUserQueueKey(eventId, userId);

        String existingToken = redisTemplate.opsForValue().get(userQueueKey);
        if (existingToken != null) {
            Long existingRank = redisTemplate.opsForZSet().rank(queueKey, existingToken);
            if (existingRank != null) {
                return new QueueJoinResponse(existingToken, userId, eventId, existingRank + 1);
            }

            redisTemplate.delete(userQueueKey);
            redisTemplate.delete(buildQueueMemberKey(eventId, existingToken));
        }

        String queueToken = UUID.randomUUID().toString();
        long score = System.currentTimeMillis();

        redisTemplate.opsForZSet().add(queueKey, queueToken, score);
        redisTemplate.opsForValue().set(userQueueKey, queueToken);
        redisTemplate.opsForValue().set(buildQueueMemberKey(eventId, queueToken), String.valueOf(userId));

        Long rank = redisTemplate.opsForZSet().rank(queueKey, queueToken);
        long position = rank == null ? 0L : rank + 1;

        return new QueueJoinResponse(queueToken, userId, eventId, position);
    }

    public QueuePositionResponse getPosition(Long eventId, String queueToken) {
        String queueKey = buildQueueKey(eventId);
        Long rank = redisTemplate.opsForZSet().rank(queueKey, queueToken);

        if (rank == null) {
            return new QueuePositionResponse(queueToken, eventId, -1L, 0L);
        }

        long position = rank + 1;
        long estimatedWaitSeconds = rank * DEFAULT_WAIT_SECONDS_PER_PERSON;

        return new QueuePositionResponse(queueToken, eventId, position, estimatedWaitSeconds);
    }

    public List<QueueEnterResponse> allowNextUsers(Long eventId, long count) {
        String queueKey = buildQueueKey(eventId);
        Set<String> waitingTokens = redisTemplate.opsForZSet().range(queueKey, 0, count - 1);

        List<QueueEnterResponse> responses = new ArrayList<>();
        if (waitingTokens == null || waitingTokens.isEmpty()) {
            return responses;
        }

        for (String waitingToken : waitingTokens) {
            String userIdValue = redisTemplate.opsForValue().get(buildQueueMemberKey(eventId, waitingToken));
            if (userIdValue == null) {
                redisTemplate.opsForZSet().remove(queueKey, waitingToken);
                continue;
            }

            Long userId = Long.parseLong(userIdValue);
            String entryTokenValue = UUID.randomUUID().toString();
            QueueToken entryToken = new QueueToken(
                    eventId,
                    userId,
                    entryTokenValue,
                    LocalDateTime.now().plusSeconds(DEFAULT_ENTER_TTL_SECONDS)
            );

            redisTemplate.opsForZSet().remove(queueKey, waitingToken);
            redisTemplate.delete(buildUserQueueKey(eventId, userId));
            redisTemplate.delete(buildQueueMemberKey(eventId, waitingToken));
            redisTemplate.opsForValue().set(
                    buildEnterKey(eventId, entryToken.token()),
                    serialize(entryToken),
                    Duration.ofSeconds(DEFAULT_ENTER_TTL_SECONDS)
            );

            responses.add(new QueueEnterResponse(
                    entryToken.token(),
                    eventId,
                    true,
                    DEFAULT_ENTER_TTL_SECONDS
            ));
        }

        return responses;
    }

    public QueueEnterResponse canEnter(Long eventId, String queueToken) {
        String enterKey = buildEnterKey(eventId, queueToken);
        Boolean allowed = redisTemplate.hasKey(enterKey);
        Long expiresInSeconds = redisTemplate.getExpire(enterKey);

        return new QueueEnterResponse(
                queueToken,
                eventId,
                Boolean.TRUE.equals(allowed),
                expiresInSeconds == null || expiresInSeconds < 0 ? 0L : expiresInSeconds
        );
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
