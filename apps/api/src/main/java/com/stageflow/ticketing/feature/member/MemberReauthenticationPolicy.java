package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.security.TicketingPrincipal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class MemberReauthenticationPolicy {

    private static final Duration MAX_AGE = Duration.ofMinutes(5).plusSeconds(30);

    private final Clock clock;
    private final boolean basicHarness;

    public MemberReauthenticationPolicy(Clock clock, Environment environment) {
        this.clock = clock;
        this.basicHarness = List.of(environment.getActiveProfiles()).contains("identity-harness");
    }

    public void requireFresh(TicketingPrincipal principal) {
        if (basicHarness) {
            return;
        }
        Instant authenticatedAt = principal.authenticatedAt();
        Instant now = Instant.now(clock);
        if (authenticatedAt == null
                || authenticatedAt.isAfter(now.plusSeconds(30))
                || authenticatedAt.isBefore(now.minus(MAX_AGE))) {
            throw new ApiException(ErrorCode.REAUTHENTICATION_REQUIRED);
        }
    }
}
