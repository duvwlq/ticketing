package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.security.identity.ExternalIdentity;
import com.stageflow.ticketing.common.security.identity.ExternalIdentityKey;
import com.stageflow.ticketing.common.security.identity.ExternalIdentityRepository;
import com.stageflow.ticketing.common.security.identity.PrincipalType;
import com.stageflow.ticketing.common.observability.BoundaryTelemetry;
import io.micrometer.observation.ObservationRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class MemberProvisioningService {

    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);

    private final MemberRepository members;
    private final ExternalIdentityRepository identities;
    private final VerificationChallengeRepository challenges;
    private final MemberAuditRepository audit;
    private final VerificationDeliveryPort delivery;
    private final MemberEmailCanonicalizer emails;
    private final VerificationTokenService tokens;
    private final MemberTransactionExecutor transactions;
    private final Clock clock;
    private final String issuer;
    private final BoundaryTelemetry boundaryTelemetry;

    @Autowired
    public MemberProvisioningService(
            MemberRepository members,
            ExternalIdentityRepository identities,
            VerificationChallengeRepository challenges,
            MemberAuditRepository audit,
            VerificationDeliveryPort delivery,
            MemberEmailCanonicalizer emails,
            VerificationTokenService tokens,
            MemberTransactionExecutor transactions,
            Clock clock,
            @Value("${ticketing.identity.issuer-uri:https://issuer.stageflow.test}") String issuer,
            BoundaryTelemetry boundaryTelemetry
    ) {
        this.members = members;
        this.identities = identities;
        this.challenges = challenges;
        this.audit = audit;
        this.delivery = delivery;
        this.emails = emails;
        this.tokens = tokens;
        this.transactions = transactions;
        this.clock = clock;
        this.issuer = issuer;
        this.boundaryTelemetry = boundaryTelemetry;
    }

    public MemberProvisioningService(
            MemberRepository members,
            ExternalIdentityRepository identities,
            VerificationChallengeRepository challenges,
            MemberAuditRepository audit,
            VerificationDeliveryPort delivery,
            MemberEmailCanonicalizer emails,
            VerificationTokenService tokens,
            MemberTransactionExecutor transactions,
            Clock clock,
            String issuer
    ) {
        this(
                members, identities, challenges, audit, delivery, emails, tokens,
                transactions, clock, issuer, new BoundaryTelemetry(ObservationRegistry.NOOP)
        );
    }

    public Member provision(String subject, String name, String requestedEmail) {
        try {
            return transactions.execute(() -> provisionAtomically(subject, name, requestedEmail));
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(ErrorCode.MEMBER_IDENTITY_CONFLICT);
        }
    }

    private Member provisionAtomically(String subject, String name, String requestedEmail) {
        ExternalIdentityKey key = new ExternalIdentityKey(issuer, subject);
        if (identities.findByKey(key).isPresent()) {
            throw new ApiException(ErrorCode.MEMBER_IDENTITY_CONFLICT);
        }
        String email = emails.canonicalize(requestedEmail);
        Member member = members.create(name.trim(), null, email, MemberStatus.PENDING_VERIFICATION);
        if (!members.claimEmail(member.id(), email, EmailClaimType.PENDING)) {
            members.deleteUnprovisioned(member.id());
            throw new ApiException(ErrorCode.MEMBER_EMAIL_CONFLICT);
        }
        identities.create(new ExternalIdentity(key, PrincipalType.USER, member.id()));

        Instant now = Instant.now(clock);
        String rawToken = tokens.generate();
        challenges.replace(member.id(), tokens.digest(rawToken), 1, now, now.plus(TOKEN_TTL));
        audit.append(new MemberAuditEvent(
                "OPERATOR", null, "MEMBER_PROVISIONED", member.id(), null, now
        ));
        boundaryTelemetry.verificationDelivery(
                () -> delivery.deliver(member.id(), email, rawToken));
        return member;
    }
}
