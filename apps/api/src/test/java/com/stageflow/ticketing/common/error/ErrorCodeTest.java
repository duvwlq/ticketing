package com.stageflow.ticketing.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ErrorCodeTest {

    @Test
    void representsEveryMvpContractErrorCode() {
        assertThat(EnumSet.allOf(ErrorCode.class)).hasSize(46);
        assertThat(ErrorCode.INVALID_REQUEST.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ErrorCode.INVALID_HOST.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ErrorCode.HTTPS_REQUIRED.status()).isEqualTo(HttpStatus.UPGRADE_REQUIRED);
        assertThat(ErrorCode.UNAUTHENTICATED.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(ErrorCode.ACCESS_DENIED.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ErrorCode.QUEUE_TOKEN_MISSING.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(ErrorCode.QUEUE_TOKEN_INVALID.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ErrorCode.EVENT_NOT_FOUND.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ErrorCode.SEAT_NOT_RESERVABLE.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ErrorCode.MEMBER_NOT_ACTIVE.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ErrorCode.VERIFICATION_TOKEN_EXPIRED.status()).isEqualTo(HttpStatus.GONE);
        assertThat(ErrorCode.VERIFICATION_RESEND_TOO_SOON.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(ErrorCode.RATE_LIMITED.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(ErrorCode.RATE_LIMIT_UNAVAILABLE.status())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(ErrorCode.PAYMENT_NOT_FOUND.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ErrorCode.PAYMENT_NOT_PAYABLE.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ErrorCode.PAYMENT_TRANSIENT_CONFLICT.status())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(ErrorCode.WEBHOOK_UNAUTHENTICATED.status())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
