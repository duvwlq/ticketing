package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.observability.BoundaryTelemetry;
import io.micrometer.observation.ObservationRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class MemberVerificationService {

    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);

    private final MemberRepository members;
    private final VerificationChallengeRepository challenges;
    private final MemberAuditRepository audit;
    private final VerificationDeliveryPort delivery;
    private final VerificationTokenService tokens;
    private final MemberTransactionExecutor transactions;
    private final Clock clock;
    private final BoundaryTelemetry boundaryTelemetry;

    @Autowired
    public MemberVerificationService(
            MemberRepository members,
            VerificationChallengeRepository challenges,
            MemberAuditRepository audit,
            VerificationDeliveryPort delivery,
            VerificationTokenService tokens,
            MemberTransactionExecutor transactions,
            Clock clock,
            BoundaryTelemetry boundaryTelemetry
    ) {
        this.members = members;
        this.challenges = challenges;
        this.audit = audit;
        this.delivery = delivery;
        this.tokens = tokens;
        this.transactions = transactions;
        this.clock = clock;
        this.boundaryTelemetry = boundaryTelemetry;
    }

    public MemberVerificationService(
            MemberRepository members,
            VerificationChallengeRepository challenges,
            MemberAuditRepository audit,
            VerificationDeliveryPort delivery,
            VerificationTokenService tokens,
            MemberTransactionExecutor transactions,
            Clock clock
    ) {
        this(
                members, challenges, audit, delivery, tokens, transactions, clock,
                new BoundaryTelemetry(ObservationRegistry.NOOP)
        );
    }

    public Member consume(String rawToken) {
        if (!tokens.validShape(rawToken)) {
            throw new ApiException(ErrorCode.VERIFICATION_TOKEN_INVALID);
        }
        return transactions.execute(() -> consumeAtomically(tokens.digest(rawToken)));
    }

    public void resend(long userId) {
        transactions.execute(() -> {
            Member member = memberForUpdate(userId);
            if (member.status() != MemberStatus.PENDING_VERIFICATION || member.pendingEmail() == null) {
                throw new ApiException(ErrorCode.MEMBER_STATE_CONFLICT);
            }
            Instant now = Instant.now(clock);
            VerificationChallenge current = challenges.findByUserIdForUpdate(userId)
                    .orElseThrow(() -> new ApiException(ErrorCode.VERIFICATION_TOKEN_INVALID));
            if (now.isBefore(current.issuedAt().plus(RESEND_COOLDOWN))) {
                throw new ApiException(ErrorCode.VERIFICATION_RESEND_TOO_SOON);
            }
            String rawToken = tokens.generate();
            challenges.replace(
                    userId, tokens.digest(rawToken), current.generation() + 1,
                    now, now.plus(TOKEN_TTL)
            );
            audit.append(new MemberAuditEvent(
                    "MEMBER", userId, "VERIFICATION_RESENT", userId, null, now
            ));
            boundaryTelemetry.verificationDelivery(
                    () -> delivery.deliver(userId, member.pendingEmail(), rawToken));
            return null;
        });
    }

    private Member consumeAtomically(String digest) {
        VerificationChallenge challenge = challenges.findByDigestForUpdate(digest)
                .orElseThrow(() -> new ApiException(ErrorCode.VERIFICATION_TOKEN_INVALID));
        if (!tokens.digestMatches(challenge.tokenDigest(), digest)) {
            throw new ApiException(ErrorCode.VERIFICATION_TOKEN_INVALID);
        }
        if (challenge.consumed()) {
            throw new ApiException(ErrorCode.VERIFICATION_TOKEN_INVALID);
        }
        Instant now = Instant.now(clock);
        if (challenge.expiredAt(now)) {
            throw new ApiException(ErrorCode.VERIFICATION_TOKEN_EXPIRED);
        }
        Member member = memberForUpdate(challenge.userId());
        if (member.status() != MemberStatus.PENDING_VERIFICATION || member.pendingEmail() == null) {
            throw new ApiException(ErrorCode.MEMBER_STATE_CONFLICT);
        }

        members.releaseEmail(member.id(), EmailClaimType.CURRENT);
        members.releaseEmail(member.id(), EmailClaimType.PENDING);
        if (!members.claimEmail(member.id(), member.pendingEmail(), EmailClaimType.CURRENT)) {
            throw new ApiException(ErrorCode.MEMBER_EMAIL_CONFLICT);
        }
        Member active = members.updateProfile(
                member.id(), member.version(), member.name(), member.pendingEmail(), null,
                MemberStatus.ACTIVE, now
        ).orElseThrow(() -> new ApiException(ErrorCode.MEMBER_VERSION_CONFLICT));
        challenges.markConsumed(member.id(), challenge.generation(), now);
        audit.append(new MemberAuditEvent(
                "MEMBER", member.id(), "EMAIL_VERIFIED", member.id(), null, now
        ));
        return active;
    }

    private Member memberForUpdate(long userId) {
        return members.findByIdForUpdate(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.MEMBER_NOT_FOUND));
    }
}
