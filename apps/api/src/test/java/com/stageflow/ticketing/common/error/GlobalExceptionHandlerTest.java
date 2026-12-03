package com.stageflow.ticketing.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.common.api.ErrorResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.CannotAcquireLockException;

class GlobalExceptionHandlerTest {

    private static final Instant NOW = Instant.parse("2026-07-01T10:00:00Z");
    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void mapsApiExceptionToContractResponse() {
        ResponseEntity<ErrorResponse> response = handler.handleApiException(
                new ApiException(ErrorCode.SEAT_NOT_RESERVABLE)
        );

        assertThat(response.getStatusCode()).isEqualTo(ErrorCode.SEAT_NOT_RESERVABLE.status());
        assertThat(response.getBody()).isEqualTo(new ErrorResponse(
                "SEAT_NOT_RESERVABLE",
                "Seat is not reservable",
                NOW
        ));
    }

    @Test
    void supportsContextSpecificMessageWithoutChangingErrorCode() {
        ResponseEntity<ErrorResponse> response = handler.handleApiException(
                new ApiException(ErrorCode.EVENT_NOT_FOUND, "Event 10 not found")
        );

        assertThat(response.getBody()).isEqualTo(new ErrorResponse(
                "EVENT_NOT_FOUND",
                "Event 10 not found",
                NOW
        ));
    }

    @Test
    void mapsDatabaseLockTimeoutToRetryablePaymentContract() {
        ResponseEntity<ErrorResponse> response = handler.handleTransientLockConflict(
                new CannotAcquireLockException("lock timeout"));

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("1");
        assertThat(response.getBody()).isEqualTo(new ErrorResponse(
                "PAYMENT_TRANSIENT_CONFLICT",
                "Payment transaction should be retried",
                NOW
        ));
    }
}
