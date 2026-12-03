package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class PaymentDigests {

    private PaymentDigests() {
    }

    public static String idempotencyKeyHash(String rawKey) {
        if (rawKey == null || rawKey.length() < 16 || rawKey.length() > 128
                || rawKey.chars().anyMatch(value -> value < 0x21 || value > 0x7e)) {
            throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_INVALID);
        }
        return sha256(rawKey);
    }

    public static String sha256(String value) {
        return sha256(value.getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256(byte[] value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
