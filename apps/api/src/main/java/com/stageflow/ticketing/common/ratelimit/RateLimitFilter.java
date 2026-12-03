package com.stageflow.ticketing.common.ratelimit;

import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.observability.TelemetryErrorContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Optional;
import org.springframework.web.filter.OncePerRequestFilter;

public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final RateLimitClassifier classifier;
    private final RateLimitKeyDigester digester;
    private final RateLimiter limiter;
    private final RateLimitResponseWriter responseWriter;
    private final RateLimitTelemetry telemetry;
    private final Clock clock;

    public RateLimitFilter(
            RateLimitProperties properties,
            RateLimitClassifier classifier,
            RateLimitKeyDigester digester,
            RateLimiter limiter,
            RateLimitResponseWriter responseWriter,
            RateLimitTelemetry telemetry,
            Clock clock
    ) {
        this.properties = properties;
        this.classifier = classifier;
        this.digester = digester;
        this.limiter = limiter;
        this.responseWriter = responseWriter;
        this.telemetry = telemetry;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.isEnabled();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Optional<RateLimitTarget> classified = classifier.classify(request);
        if (classified.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        RateLimitTarget target = classified.get();
        RateLimitRule rule = properties.rule(target.policy(), target.cost());
        String key = digester.digest(target.policy().name() + "|" + target.identityMaterial());
        try {
            RateLimitDecision decision = limiter.consume(rule, key, clock.instant());
            if (!decision.allowed()) {
                telemetry.record(target.policy(), "rejected");
                TelemetryErrorContext.set(request, ErrorCode.RATE_LIMITED);
                responseWriter.rateLimited(response, decision.retryAfterSeconds());
                return;
            }
            telemetry.record(target.policy(), "allowed");
        } catch (RateLimitStoreException exception) {
            telemetry.record(target.policy(), "store_unavailable");
            if (target.policy().failureMode() == RateLimitPolicy.FailureMode.FAIL_CLOSED) {
                TelemetryErrorContext.set(request, ErrorCode.RATE_LIMIT_UNAVAILABLE);
                responseWriter.unavailable(response);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
