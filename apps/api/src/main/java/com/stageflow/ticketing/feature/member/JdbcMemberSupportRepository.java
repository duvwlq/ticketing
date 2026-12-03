package com.stageflow.ticketing.feature.member;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("db")
public class JdbcMemberSupportRepository
        implements VerificationChallengeRepository, MemberAuditRepository {

    private final JdbcTemplate jdbc;

    public JdbcMemberSupportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<VerificationChallenge> findByUserIdForUpdate(long userId) {
        return jdbc.query("""
                select user_id, token_digest, generation, issued_at, expires_at, consumed_at
                from member_verification_challenges where user_id = ? for update
                """, JdbcMemberSupportRepository::mapChallenge, userId).stream().findFirst();
    }

    @Override
    public Optional<VerificationChallenge> findByDigestForUpdate(String digest) {
        return jdbc.query("""
                select user_id, token_digest, generation, issued_at, expires_at, consumed_at
                from member_verification_challenges where token_digest = ? for update
                """, JdbcMemberSupportRepository::mapChallenge, digest).stream().findFirst();
    }

    @Override
    public VerificationChallenge replace(
            long userId,
            String digest,
            long generation,
            Instant issuedAt,
            Instant expiresAt
    ) {
        jdbc.update("""
                insert into member_verification_challenges
                    (user_id, token_digest, generation, issued_at, expires_at, consumed_at)
                values (?, ?, ?, ?, ?, null)
                on duplicate key update
                    token_digest = values(token_digest),
                    generation = values(generation),
                    issued_at = values(issued_at),
                    expires_at = values(expires_at),
                    consumed_at = null
                """, userId, digest, generation, Timestamp.from(issuedAt), Timestamp.from(expiresAt));
        return new VerificationChallenge(userId, digest, generation, issuedAt, expiresAt, null);
    }

    @Override
    public void markConsumed(long userId, long generation, Instant consumedAt) {
        jdbc.update("""
                update member_verification_challenges set consumed_at = ?
                where user_id = ? and generation = ? and consumed_at is null
                """, Timestamp.from(consumedAt), userId, generation);
    }

    @Override
    public void append(MemberAuditEvent event) {
        jdbc.update("""
                insert into member_audit_events
                    (actor_type, actor_user_id, action, target_user_id, reason, created_at)
                values (?, ?, ?, ?, ?, ?)
                """, event.actorType(), event.actorUserId(), event.action(),
                event.targetUserId(), event.reason(), Timestamp.from(event.createdAt()));
    }

    @Override
    public List<MemberAuditEvent> findByTargetUserId(long targetUserId) {
        return jdbc.query("""
                select actor_type, actor_user_id, action, target_user_id, reason, created_at
                from member_audit_events where target_user_id = ? order by created_at
                """, (resultSet, row) -> new MemberAuditEvent(
                resultSet.getString("actor_type"),
                nullableLong(resultSet, "actor_user_id"),
                resultSet.getString("action"),
                resultSet.getLong("target_user_id"),
                resultSet.getString("reason"),
                resultSet.getTimestamp("created_at").toInstant()
        ), targetUserId);
    }

    private static VerificationChallenge mapChallenge(ResultSet resultSet, int row) throws SQLException {
        var consumed = resultSet.getTimestamp("consumed_at");
        return new VerificationChallenge(
                resultSet.getLong("user_id"),
                resultSet.getString("token_digest"),
                resultSet.getLong("generation"),
                resultSet.getTimestamp("issued_at").toInstant(),
                resultSet.getTimestamp("expires_at").toInstant(),
                consumed == null ? null : consumed.toInstant()
        );
    }

    private static Long nullableLong(ResultSet resultSet, String column) throws SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }
}
