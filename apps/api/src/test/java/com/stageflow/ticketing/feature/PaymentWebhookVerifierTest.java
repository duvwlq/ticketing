package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.PaymentProviderProperties;
import com.stageflow.ticketing.feature.payment.PaymentWebhookVerifier;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class PaymentWebhookVerifierTest {

    private static final Instant NOW = Instant.parse("2026-07-29T00:00:00Z");
    private static final String CURRENT = "current-webhook-secret-at-least-32-characters";
    private static final String PREVIOUS = "previous-webhook-secret-at-least-32-characters";

    @Test
    void acceptsExactRawBodyWithCurrentOrPreviousRotationKey() {
        PaymentWebhookVerifier verifier = verifier();
        byte[] body = "{\"type\":\"payment.approved\"}".getBytes(StandardCharsets.UTF_8);
        String timestamp = Long.toString(NOW.getEpochSecond());

        var current = verifier.verify(
                "event-0001", timestamp, signature(CURRENT, timestamp, body), body);
        var previous = verifier.verify(
                "event-0002", timestamp, signature(PREVIOUS, timestamp, body), body);
        String pastBoundary = Long.toString(NOW.minusSeconds(300).getEpochSecond());
        String futureBoundary = Long.toString(NOW.plusSeconds(300).getEpochSecond());
        verifier.verify(
                "event-past-boundary",
                pastBoundary,
                signature(CURRENT, pastBoundary, body),
                body);
        verifier.verify(
                "event-future-boundary",
                futureBoundary,
                signature(CURRENT, futureBoundary, body),
                body);

        assertThat(current.payloadDigest()).hasSize(64);
        assertThat(previous.payloadDigest()).isEqualTo(current.payloadDigest());
    }

    @Test
    void rejectsChangedBodyStaleTimestampAndOversizedPayload() {
        PaymentWebhookVerifier verifier = verifier();
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        String timestamp = Long.toString(NOW.getEpochSecond());
        String signature = signature(CURRENT, timestamp, body);

        assertError(
                () -> verifier.verify(
                        "event-0003", timestamp, signature,
                        "{\"changed\":true}".getBytes(StandardCharsets.UTF_8)),
                ErrorCode.WEBHOOK_UNAUTHENTICATED);

        String stale = Long.toString(NOW.minusSeconds(301).getEpochSecond());
        assertError(
                () -> verifier.verify(
                        "event-0004", stale, signature(CURRENT, stale, body), body),
                ErrorCode.WEBHOOK_UNAUTHENTICATED);
        String future = Long.toString(NOW.plusSeconds(301).getEpochSecond());
        assertError(
                () -> verifier.verify(
                        "event-future-stale",
                        future,
                        signature(CURRENT, future, body),
                        body),
                ErrorCode.WEBHOOK_UNAUTHENTICATED);

        assertError(
                () -> verifier.verify(
                        "event-0005", timestamp, signature,
                        new byte[PaymentWebhookVerifier.MAX_BODY_BYTES + 1]),
                ErrorCode.WEBHOOK_INVALID);
    }

    private PaymentWebhookVerifier verifier() {
        PaymentProviderProperties properties = new PaymentProviderProperties();
        properties.setWebhookSecret(CURRENT);
        properties.setPreviousWebhookSecret(PREVIOUS);
        return new PaymentWebhookVerifier(
                properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private String signature(String secret, String timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return "v1=" + HexFormat.of().formatHex(mac.doFinal(body));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void assertError(Runnable operation, ErrorCode expected) {
        assertThatThrownBy(operation::run)
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).errorCode())
                .isEqualTo(expected);
    }
}
