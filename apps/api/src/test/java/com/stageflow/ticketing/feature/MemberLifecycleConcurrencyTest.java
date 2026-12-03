package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.security.identity.InMemoryExternalIdentityRepository;
import com.stageflow.ticketing.feature.member.CapturingVerificationDelivery;
import com.stageflow.ticketing.feature.member.InMemoryMemberRepository;
import com.stageflow.ticketing.feature.member.InMemoryMemberSupportRepository;
import com.stageflow.ticketing.feature.member.Member;
import com.stageflow.ticketing.feature.member.MemberEmailCanonicalizer;
import com.stageflow.ticketing.feature.member.MemberProvisioningService;
import com.stageflow.ticketing.feature.member.MemberStatus;
import com.stageflow.ticketing.feature.member.MemberVerificationService;
import com.stageflow.ticketing.feature.member.SynchronizedMemberTransactionExecutor;
import com.stageflow.ticketing.feature.member.VerificationTokenService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class MemberLifecycleConcurrencyTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-07-24T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void allowsOneProvisioningWinnerForSameIdentityAndEmail() throws Exception {
        Harness harness = new Harness();

        List<Object> identityResults = race(
                () -> provisionOrCode(harness.provisioning, "same-subject", "one@example.com"),
                () -> provisionOrCode(harness.provisioning, "same-subject", "two@example.com")
        );
        assertThat(identityResults).filteredOn(Member.class::isInstance).hasSize(1);
        assertThat(identityResults).contains(ErrorCode.MEMBER_IDENTITY_CONFLICT);

        List<Object> emailResults = race(
                () -> provisionOrCode(harness.provisioning, "email-subject-1", "shared@example.com"),
                () -> provisionOrCode(harness.provisioning, "email-subject-2", "SHARED@example.com")
        );
        assertThat(emailResults).filteredOn(Member.class::isInstance).hasSize(1);
        assertThat(emailResults).contains(ErrorCode.MEMBER_EMAIL_CONFLICT);
    }

    @Test
    void allowsOneVerificationWinnerAndKeepsMemberActive() throws Exception {
        Harness harness = new Harness();
        Member pending = harness.provisioning.provision(
                "verify-race", "Verify Race", "verify@example.com");
        String token = harness.delivery.latestFor(pending.id()).orElseThrow().rawToken();

        List<Object> results = race(
                () -> consumeOrCode(harness.verification, token),
                () -> consumeOrCode(harness.verification, token)
        );

        assertThat(results).filteredOn(Member.class::isInstance).hasSize(1);
        assertThat(results).contains(ErrorCode.VERIFICATION_TOKEN_INVALID);
        assertThat(harness.members.findById(pending.id()).orElseThrow().status())
                .isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void resendInvalidatesOldGenerationAfterCooldown() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-24T00:00:00Z"));
        Harness harness = new Harness(clock);
        Member pending = harness.provisioning.provision(
                "resend-user", "Resend User", "resend@example.com");
        String oldToken = harness.delivery.latestFor(pending.id()).orElseThrow().rawToken();

        clock.advanceSeconds(60);
        harness.verification.resend(pending.id());
        String newToken = harness.delivery.latestFor(pending.id()).orElseThrow().rawToken();

        assertThat(consumeOrCode(harness.verification, oldToken))
                .isEqualTo(ErrorCode.VERIFICATION_TOKEN_INVALID);
        assertThat(harness.verification.consume(newToken).status()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void acceptsExactExpiryBoundaryAndRejectsAfterIt() {
        MutableClock boundaryClock = new MutableClock(Instant.parse("2026-07-24T00:00:00Z"));
        Harness boundary = new Harness(boundaryClock);
        Member exact = boundary.provisioning.provision(
                "exact-expiry", "Exact Expiry", "exact@example.com");
        String exactToken = boundary.delivery.latestFor(exact.id()).orElseThrow().rawToken();
        boundaryClock.advanceSeconds(1800);
        assertThat(boundary.verification.consume(exactToken).status()).isEqualTo(MemberStatus.ACTIVE);

        MutableClock expiredClock = new MutableClock(Instant.parse("2026-07-24T00:00:00Z"));
        Harness expired = new Harness(expiredClock);
        Member late = expired.provisioning.provision(
                "late-expiry", "Late Expiry", "late@example.com");
        String lateToken = expired.delivery.latestFor(late.id()).orElseThrow().rawToken();
        expiredClock.advanceSeconds(1801);
        assertThat(consumeOrCode(expired.verification, lateToken))
                .isEqualTo(ErrorCode.VERIFICATION_TOKEN_EXPIRED);
    }

    private List<Object> race(Callable<Object> first, Callable<Object> second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            var futures = executor.invokeAll(List.of(first, second));
            return futures.stream().map(future -> {
                try {
                    return future.get();
                } catch (Exception exception) {
                    throw new AssertionError(exception);
                }
            }).toList();
        } finally {
            executor.shutdownNow();
        }
    }

    private Object provisionOrCode(MemberProvisioningService service, String subject, String email) {
        try {
            return service.provision(subject, "Member", email);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private Object consumeOrCode(MemberVerificationService service, String token) {
        try {
            return service.consume(token);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private static final class Harness {
        private final InMemoryMemberRepository members = new InMemoryMemberRepository();
        private final InMemoryMemberSupportRepository support = new InMemoryMemberSupportRepository();
        private final CapturingVerificationDelivery delivery = new CapturingVerificationDelivery();
        private final VerificationTokenService tokens = new VerificationTokenService();
        private final SynchronizedMemberTransactionExecutor transactions =
                new SynchronizedMemberTransactionExecutor();
        private final MemberProvisioningService provisioning;
        private final MemberVerificationService verification;

        private Harness() {
            this(CLOCK);
        }

        private Harness(Clock clock) {
            provisioning = new MemberProvisioningService(
                    members,
                    new InMemoryExternalIdentityRepository("https://issuer.stageflow.test"),
                    support,
                    support,
                    delivery,
                    new MemberEmailCanonicalizer(),
                    tokens,
                    transactions,
                    clock,
                    "https://issuer.stageflow.test"
            );
            verification = new MemberVerificationService(
                    members, support, support, delivery, tokens, transactions, clock
            );
        }
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
