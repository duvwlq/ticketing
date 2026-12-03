package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.support.TransactionTemplate;

class JdbcRateLimiterFailureTest {

    @Test
    void normalizesConnectionAcquisitionFailureAsStoreFailure() {
        TransactionTemplate transactions = mock(TransactionTemplate.class);
        when(transactions.execute(any())).thenThrow(
                new CannotCreateTransactionException("database unavailable"));
        RateLimitProperties properties = new RateLimitProperties();
        JdbcRateLimiter limiter =
                new JdbcRateLimiter(mock(DataSource.class), transactions, properties);

        assertThatThrownBy(() -> limiter.consume(
                RateLimitRule.forPolicy(RateLimitPolicy.USER_WRITE),
                "f".repeat(64),
                Instant.parse("2026-07-24T00:00:00Z")
        )).isInstanceOf(RateLimitStoreException.class)
                .hasCauseInstanceOf(CannotCreateTransactionException.class);
    }
}
