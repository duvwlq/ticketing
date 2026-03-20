package com.stageflow.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stageflow.ticketing.dto.QueueEnterResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;

@ExtendWith(MockitoExtension.class)
class QueueServiceTest {

    @Mock
    private ObjectProvider<RedisTemplate<String, String>> redisTemplateProvider;

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private ZSetOperations<String, String> zSetOperations;

    private QueueService queueService;

    @BeforeEach
    void setUp() {
        queueService = new QueueService(redisTemplateProvider);
        when(redisTemplateProvider.getIfAvailable()).thenReturn(redisTemplate);
    }

    @Test
    void joinQueue_returnsExistingTokenWhenUserAlreadyJoined() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(valueOperations.get("ticket_queue:user:1:100")).thenReturn("token-1");
        when(zSetOperations.rank("ticket_queue:1", "token-1")).thenReturn(2L);

        var response = queueService.joinQueue(1L, 100L);

        assertThat(response.queueToken()).isEqualTo("token-1");
        assertThat(response.position()).isEqualTo(3L);
    }

    @Test
    void joinQueue_addsNewUserToQueueAndReturnsPosition() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(valueOperations.get("ticket_queue:user:1:100")).thenReturn(null);
        when(zSetOperations.rank(eq("ticket_queue:1"), anyString())).thenReturn(0L);

        var response = queueService.joinQueue(1L, 100L);

        assertThat(response.userId()).isEqualTo(100L);
        assertThat(response.eventId()).isEqualTo(1L);
        assertThat(response.position()).isEqualTo(1L);
        verify(valueOperations).set("ticket_queue:user:1:100", response.queueToken());
    }

    @Test
    void getPosition_returnsCurrentQueueOrderAndEstimatedWaitTime() {
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.rank("ticket_queue:1", "token-1")).thenReturn(4L);

        var response = queueService.getPosition(1L, "token-1");

        assertThat(response.position()).isEqualTo(5L);
        assertThat(response.estimatedWaitSeconds()).isEqualTo(12L);
    }

    @Test
    void allowNextUsers_marksUsersAsAllowedToEnter() {
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(zSetOperations.range("ticket_queue:1", 0, 1)).thenReturn(new HashSet<>(Set.of("token-1", "token-2")));
        when(valueOperations.get("ticket_queue:member:1:token-1")).thenReturn("100");
        when(valueOperations.get("ticket_queue:member:1:token-2")).thenReturn("101");

        List<QueueEnterResponse> responses = queueService.allowNextUsers(1L, 2L);

        assertThat(responses).hasSize(2);
        assertThat(responses).allMatch(QueueEnterResponse::enterAllowed);
        verify(valueOperations, times(2))
                .set(startsWith("ticket_queue:enter:1:"), anyString(), eq(Duration.ofMinutes(5)));
    }
}
