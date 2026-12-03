package com.stageflow.ticketing.common.observability;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class TelemetryContextFactory {

    private static final Pattern CORRELATION_ID =
            Pattern.compile("[A-Za-z0-9_-]{8,64}");
    private static final Pattern TRACEPARENT = Pattern.compile(
            "00-([0-9a-f]{32})-([0-9a-f]{16})-([0-9a-f]{2})"
    );
    private static final String ZERO_TRACE = "00000000000000000000000000000000";
    private static final String ZERO_SPAN = "0000000000000000";

    private final SecureRandom random = new SecureRandom();

    public TelemetryContext create(String correlationHeader, String traceparentHeader) {
        String correlationId = validCorrelation(correlationHeader)
                ? correlationHeader
                : UUID.randomUUID().toString();
        Matcher matcher = traceparentHeader == null
                ? TRACEPARENT.matcher("")
                : TRACEPARENT.matcher(traceparentHeader);
        String traceId = matcher.matches() && !ZERO_TRACE.equals(matcher.group(1))
                && !ZERO_SPAN.equals(matcher.group(2))
                ? matcher.group(1)
                : randomHex(16);
        return new TelemetryContext(correlationId, traceId, randomHex(8));
    }

    private boolean validCorrelation(String value) {
        return value != null && CORRELATION_ID.matcher(value).matches();
    }

    private String randomHex(int byteCount) {
        byte[] value = new byte[byteCount];
        random.nextBytes(value);
        return HexFormat.of().formatHex(value);
    }
}
