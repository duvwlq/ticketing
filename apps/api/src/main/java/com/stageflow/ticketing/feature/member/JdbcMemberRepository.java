package com.stageflow.ticketing.feature.member;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
@Profile("db")
public class JdbcMemberRepository implements MemberRepository {

    private static final RowMapper<Member> MEMBER_MAPPER = JdbcMemberRepository::mapMember;

    private final JdbcTemplate jdbc;

    public JdbcMemberRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Member create(String name, String email, String pendingEmail, MemberStatus status) {
        var keyHolder = new GeneratedKeyHolder();
        PreparedStatementCreator statement = connection -> {
            var preparedStatement = connection.prepareStatement("""
                insert into users (name, email, pending_email, status)
                values (?, ?, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS);
            preparedStatement.setString(1, name);
            preparedStatement.setString(2, email);
            preparedStatement.setString(3, pendingEmail);
            preparedStatement.setString(4, status.name());
            return preparedStatement;
        };
        jdbc.update(statement, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("MySQL did not return the generated member id");
        }
        return findById(key.longValue()).orElseThrow();
    }

    @Override
    public boolean existsById(long userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from users where id = ?)", Boolean.class, userId));
    }

    @Override
    public void deleteUnprovisioned(long userId) {
        jdbc.update("delete from users where id = ? and status = 'PENDING_VERIFICATION'", userId);
    }

    @Override
    public Optional<Member> findById(long userId) {
        return jdbc.query("""
                select id, name, email, pending_email, status, version,
                       verified_at, suspended_at, withdrawn_at
                from users where id = ?
                """, MEMBER_MAPPER, userId).stream().findFirst();
    }

    @Override
    public Optional<Member> findByIdForUpdate(long userId) {
        return jdbc.query("""
                select id, name, email, pending_email, status, version,
                       verified_at, suspended_at, withdrawn_at
                from users where id = ? for update
                """, MEMBER_MAPPER, userId).stream().findFirst();
    }

    @Override
    public Optional<Member> changeStatus(
            long userId,
            long expectedVersion,
            MemberStatus expectedStatus,
            MemberStatus targetStatus,
            Instant transitionedAt
    ) {
        int updated = jdbc.update("""
                update users
                set status = ?, version = version + 1,
                    suspended_at = case when ? = 'SUSPENDED'
                        then ? else null end
                where id = ? and version = ? and status = ?
                """, targetStatus.name(), targetStatus.name(), timestamp(transitionedAt),
                userId, expectedVersion, expectedStatus.name());
        return updated == 1 ? findById(userId) : Optional.empty();
    }

    @Override
    public Optional<Member> updateProfile(
            long userId,
            long expectedVersion,
            String name,
            String email,
            String pendingEmail,
            MemberStatus status,
            Instant verifiedAt
    ) {
        int updated = jdbc.update("""
                update users
                set name = ?, email = ?, pending_email = ?, status = ?,
                    verified_at = ?, version = version + 1
                where id = ? and version = ?
                """, name, email, pendingEmail, status.name(), timestamp(verifiedAt), userId, expectedVersion);
        return updated == 1 ? findById(userId) : Optional.empty();
    }

    @Override
    public Optional<Member> withdraw(long userId, long expectedVersion, Instant withdrawnAt) {
        int updated = jdbc.update("""
                update users
                set name = null, email = null, pending_email = null, status = 'WITHDRAWN',
                    withdrawn_at = ?, version = version + 1
                where id = ? and version = ?
                """, timestamp(withdrawnAt), userId, expectedVersion);
        if (updated == 1) {
            jdbc.update("delete from member_email_claims where user_id = ?", userId);
            return findById(userId);
        }
        return Optional.empty();
    }

    @Override
    public boolean claimEmail(long userId, String canonicalEmail, EmailClaimType claimType) {
        jdbc.update("""
                insert into member_email_locks (canonical_email)
                values (?)
                on duplicate key update canonical_email = member_email_locks.canonical_email
                """, canonicalEmail);
        jdbc.queryForObject("""
                select canonical_email from member_email_locks
                where canonical_email = ? for update
                """, String.class, canonicalEmail);
        releaseEmail(userId, claimType);
        try {
            return jdbc.update("""
                    insert into member_email_claims (canonical_email, user_id, claim_type)
                    values (?, ?, ?)
                    """, canonicalEmail, userId, claimType.name()) == 1;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    @Override
    public void releaseEmail(long userId, EmailClaimType claimType) {
        jdbc.update(
                "delete from member_email_claims where user_id = ? and claim_type = ?",
                userId, claimType.name()
        );
    }

    @Override
    public Optional<String> findClaimedEmail(long userId, EmailClaimType claimType) {
        return jdbc.query("""
                select canonical_email from member_email_claims
                where user_id = ? and claim_type = ?
                """, (resultSet, row) -> resultSet.getString(1), userId, claimType.name())
                .stream().findFirst();
    }

    private static Member mapMember(ResultSet resultSet, int row) throws SQLException {
        return new Member(
                resultSet.getLong("id"),
                resultSet.getString("name"),
                resultSet.getString("email"),
                resultSet.getString("pending_email"),
                MemberStatus.valueOf(resultSet.getString("status")),
                resultSet.getLong("version"),
                instant(resultSet, "verified_at"),
                instant(resultSet, "suspended_at"),
                instant(resultSet, "withdrawn_at")
        );
    }

    private static Instant instant(ResultSet resultSet, String column) throws SQLException {
        var value = resultSet.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
