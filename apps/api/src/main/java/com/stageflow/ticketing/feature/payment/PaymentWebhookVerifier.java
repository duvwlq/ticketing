package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class PaymentWebhookVerifier {

    public static final int MAX_BODY_BYTES = 65_536;
    private static final Duration TIMESTAMP_TOLERANCE = Duration.ofMinutes(5);

    private final PaymentProviderProperties properties;
    private final Clock clock;

    public PaymentWebhookVerifier(PaymentProviderProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public VerifiedWebhook verify(
            String eventId,
            String rawTimestamp,
            String rawSignature,
            byte[] rawBody
    ) {
        requireEventId(eventId);
        if (rawBody == null || rawBody.length == 0 || rawBody.length > MAX_BODY_BYTES) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
        long epochSeconds;
        try {
            epochSeconds = Long.parseLong(rawTimestamp);
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.WEBHOOK_UNAUTHENTICATED);
        }
        Instant signedAt;
        try {
            signedAt = Instant.ofEpochSecond(epochSeconds);
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.WEBHOOK_UNAUTHENTICATED);
        }
        Duration age = Duration.between(signedAt, Instant.now(clock)).abs();
        if (age.compareTo(TIMESTAMP_TOLERANCE) > 0) {
            throw new ApiException(ErrorCode.WEBHOOK_UNAUTHENTICATED);
        }
        byte[] supplied = parseSignature(rawSignature);
        byte[] signedBytes = signedBytes(rawTimestamp, rawBody);
        boolean valid = matches(properties.getWebhookSecret(), signedBytes, supplied)
                || matches(properties.getPreviousWebhookSecret(), signedBytes, supplied);
        if (!valid) {
            throw new ApiException(ErrorCode.WEBHOOK_UNAUTHENTICATED);
        }
        return new VerifiedWebhook(
                eventId,
                signedAt,
                PaymentDigests.sha256(rawBody)
        );
    }

    private void requireEventId(String eventId) {
        if (eventId == null || eventId.length() < 8 || eventId.length() > 100
                || eventId.chars().anyMatch(value -> value < 0x21 || value > 0x7e)) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
    }

    private byte[] parseSignature(String rawSignature) {
        if (rawSignature == null || !rawSignature.matches("v1=[0-9a-f]{64}")) {
            throw new ApiException(ErrorCode.WEBHOOK_UNAUTHENTICATED);
        }
        return HexFormat.of().parseHex(rawSignature.substring(3));
    }

    private byte[] signedBytes(String timestamp, byte[] body) {
        byte[] prefix = (timestamp + ".").getBytes(StandardCharsets.UTF_8);
        byte[] value = new byte[prefix.length + body.length];
        System.arraycopy(prefix, 0, value, 0, prefix.length);
        System.arraycopy(body, 0, value, prefix.length, body.length);
        return value;
    }

    private boolean matches(String secret, byte[] signedBytes, byte[] supplied) {
        if (secret == null || secret.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return MessageDigest.isEqual(mac.doFinal(signedBytes), supplied);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }

    public record VerifiedWebhook(
            String eventId,
            Instant signedAt,
            String payloadDigest
    ) {
    }
}
