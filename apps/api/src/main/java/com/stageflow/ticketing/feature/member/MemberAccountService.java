package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.common.observability.BoundaryTelemetry;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class MemberAccountService {

    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);

    private final MemberRepository members;
    private final VerificationChallengeRepository challenges;
    private final MemberAuditRepository audit;
    private final VerificationDeliveryPort delivery;
    private final VerificationTokenService tokens;
    private final MemberEmailCanonicalizer emails;
    private final ReservationRepository reservations;
    private final MemberTransactionExecutor transactions;
    private final Clock clock;
    private final BoundaryTelemetry boundaryTelemetry;

    public MemberAccountService(
            MemberRepository members,
            VerificationChallengeRepository challenges,
            MemberAuditRepository audit,
            VerificationDeliveryPort delivery,
            VerificationTokenService tokens,
            MemberEmailCanonicalizer emails,
            ReservationRepository reservations,
            MemberTransactionExecutor transactions,
            Clock clock,
            BoundaryTelemetry boundaryTelemetry
    ) {
        this.members = members;
        this.challenges = challenges;
        this.audit = audit;
        this.delivery = delivery;
        this.tokens = tokens;
        this.emails = emails;
        this.reservations = reservations;
        this.transactions = transactions;
        this.clock = clock;
        this.boundaryTelemetry = boundaryTelemetry;
    }

    public Member profile(long userId) {
        return requireMember(userId);
    }

    public Member updateName(long userId, long expectedVersion, String requestedName) {
        return transactions.execute(() -> {
            Member member = lock(userId);
            requireVersion(member, expectedVersion);
            requireStatus(member, MemberStatus.ACTIVE);
            String name = Normalizer.normalize(requestedName.trim(), Normalizer.Form.NFC);
            return members.updateProfile(
                    userId, member.version(), name, member.email(), member.pendingEmail(),
                    member.status(), member.verifiedAt()
            ).orElseThrow(() -> new ApiException(ErrorCode.MEMBER_VERSION_CONFLICT));
        });
    }

    public Member changeEmail(long userId, long expectedVersion, String requestedEmail) {
        return transactions.execute(() -> {
            Member member = lock(userId);
            requireVersion(member, expectedVersion);
            requireStatus(member, MemberStatus.ACTIVE);
            String email = emails.canonicalize(requestedEmail);
            if (!members.claimEmail(userId, email, EmailClaimType.PENDING)) {
                throw new ApiException(ErrorCode.MEMBER_EMAIL_CONFLICT);
            }
            Instant now = Instant.now(clock);
            VerificationChallenge previous = challenges.findByUserIdForUpdate(userId).orElse(null);
            long generation = previous == null ? 1 : previous.generation() + 1;
            String rawToken = tokens.generate();
            challenges.replace(userId, tokens.digest(rawToken), generation, now, now.plus(TOKEN_TTL));
            Member pending = members.updateProfile(
                    userId, member.version(), member.name(), member.email(), email,
                    MemberStatus.PENDING_VERIFICATION, member.verifiedAt()
            ).orElseThrow(() -> new ApiException(ErrorCode.MEMBER_VERSION_CONFLICT));
            audit.append(new MemberAuditEvent(
                    "MEMBER", userId, "EMAIL_CHANGE_REQUESTED", userId, null, now
            ));
            boundaryTelemetry.verificationDelivery(
                    () -> delivery.deliver(userId, email, rawToken));
            return pending;
        });
    }

    public Member suspend(long targetUserId, long expectedVersion, String reason) {
        return transition(
                targetUserId, expectedVersion, MemberStatus.ACTIVE, MemberStatus.SUSPENDED,
                "OPERATOR", null, "MEMBER_SUSPENDED", reason
        );
    }

    public Member reactivate(long targetUserId, long expectedVersion, String reason) {
        return transition(
                targetUserId, expectedVersion, MemberStatus.SUSPENDED, MemberStatus.ACTIVE,
                "OPERATOR", null, "MEMBER_REACTIVATED", reason
        );
    }

    public Member withdraw(long userId, long expectedVersion) {
        return transactions.execute(() -> {
            Member member = lock(userId);
            requireVersion(member, expectedVersion);
            if (member.status() == MemberStatus.WITHDRAWN) {
                throw new ApiException(ErrorCode.MEMBER_STATE_CONFLICT);
            }
            if (reservations.existsPendingByUserId(userId)) {
                throw new ApiException(ErrorCode.MEMBER_HAS_PENDING_RESERVATION);
            }
            Instant now = Instant.now(clock);
            Member withdrawn = members.withdraw(userId, member.version(), now)
                    .orElseThrow(() -> new ApiException(ErrorCode.MEMBER_VERSION_CONFLICT));
            audit.append(new MemberAuditEvent(
                    "MEMBER", userId, "MEMBER_WITHDRAWN", userId, null, now
            ));
            return withdrawn;
        });
    }

    private Member transition(
            long userId,
            long expectedVersion,
            MemberStatus source,
            MemberStatus target,
            String actorType,
            Long actorUserId,
            String action,
            String reason
    ) {
        return transactions.execute(() -> {
            Member member = lock(userId);
            requireVersion(member, expectedVersion);
            requireStatus(member, source);
            Instant now = Instant.now(clock);
            Member changed = members.changeStatus(
                    userId, member.version(), source, target, now
            ).orElseThrow(() -> new ApiException(ErrorCode.MEMBER_VERSION_CONFLICT));
            audit.append(new MemberAuditEvent(
                    actorType, actorUserId, action, userId, reason.trim(), now
            ));
            return changed;
        });
    }

    private Member requireMember(long userId) {
        return members.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private Member lock(long userId) {
        return members.findByIdForUpdate(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private void requireVersion(Member member, long expectedVersion) {
        if (member.version() != expectedVersion) {
            throw new ApiException(ErrorCode.MEMBER_VERSION_CONFLICT);
        }
    }

    private void requireStatus(Member member, MemberStatus expected) {
        if (member.status() != expected) {
            throw new ApiException(ErrorCode.MEMBER_STATE_CONFLICT);
        }
    }
}
