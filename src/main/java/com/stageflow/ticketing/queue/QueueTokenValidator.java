package com.stageflow.ticketing.queue;

import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class QueueTokenValidator {

    @Qualifier("stageFlowRedisTemplate")
    private final ObjectProvider<RedisTemplate<String, String>> redisTemplateProvider;

    public boolean isValid(Long eventId, Long userId, String token) {
        return getValidToken(eventId, userId, token).isPresent();
    }

    public Optional<QueueToken> getValidToken(Long eventId, Long userId, String token) {
        if (eventId == null || userId == null || token == null || token.isBlank()) {
            return Optional.empty();
        }

        RedisTemplate<String, String> redisTemplate = redisTemplateProvider.getIfAvailable();
        QueueToken queueToken = redisTemplate != null
                ? readRedisToken(eventId, token, redisTemplate)
                : LocalQueueStore.getEntryToken(eventId, token).orElse(null);
        if (queueToken == null) {
            return Optional.empty();
        }

        if (!eventId.equals(queueToken.eventId())) {
            return Optional.empty();
        }
        if (!userId.equals(queueToken.userId())) {
            return Optional.empty();
        }
        if (!token.equals(queueToken.token())) {
            return Optional.empty();
        }
        if (queueToken.isExpired(LocalDateTime.now())) {
            return Optional.empty();
        }

        return Optional.of(queueToken);
    }

    private QueueToken readRedisToken(Long eventId, String token, RedisTemplate<String, String> redisTemplate) {
        String serializedToken = redisTemplate.opsForValue().get(buildEnterKey(eventId, token));
        if (serializedToken == null || serializedToken.isBlank()) {
            return null;
        }

        return deserialize(serializedToken);
    }

    private QueueToken deserialize(String serializedToken) {
        String[] parts = serializedToken.split(":", 4);
        if (parts.length != 4) {
            return null;
        }

        try {
            return new QueueToken(
                    Long.parseLong(parts[0]),
                    Long.parseLong(parts[1]),
                    parts[2],
                    LocalDateTime.parse(parts[3])
            );
        } catch (Exception exception) {
            return null;
        }
    }

    private String buildEnterKey(Long eventId, String token) {
        return "ticket_queue:enter:" + eventId + ":" + token;
    }
}
