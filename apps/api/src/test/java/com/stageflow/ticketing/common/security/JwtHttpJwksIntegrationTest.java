package com.stageflow.ticketing.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "demo", "jwt-harness"})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class JwtHttpJwksIntegrationTest {

    private static final String AUDIENCE = "stageflow-ticketing-api";
    private static final String ROLES_CLAIM = "https://stageflow.dev/roles";
    private static final String OLD_KEY = "old-key";
    private static final String NEW_KEY = "new-key";
    private static final String UNKNOWN_KEY = "unknown-key";
    private static final JwtIssuerHarness ISSUER = new JwtIssuerHarness(OLD_KEY, NEW_KEY, UNKNOWN_KEY);

    static {
        ISSUER.publish(OLD_KEY);
    }

    @Autowired
    private MockMvc mockMvc;

    @AfterAll
    static void stopIssuer() {
        ISSUER.close();
    }

    @DynamicPropertySource
    static void identityProperties(DynamicPropertyRegistry registry) {
        registry.add("ticketing.identity.issuer-uri", ISSUER::issuer);
        registry.add("ticketing.identity.jwk-set-uri", ISSUER::jwksUri);
        registry.add("ticketing.identity.jwks-cache-lifetime", () -> "PT0.5S");
        registry.add("ticketing.identity.jwks-refresh-time", () -> "PT0.4S");
    }

    @Test
    @Order(1)
    void validatesRealJwtOwnershipAcrossQueueReservationAndPayment() throws Exception {
        String user11 = validToken(OLD_KEY, "stageflow-user-11", "ticketing:user");
        String user12 = validToken(OLD_KEY, "stageflow-user-12", "ticketing:user");
        String operator = validToken(OLD_KEY, "stageflow-operator", "ticketing:operator");
        String queueToken = enterQueue(user11);

        mockMvc.perform(post("/api/demo/events/1/admit")
                        .header(HttpHeaders.AUTHORIZATION, bearer(operator)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/queue/entries/{token}", queueToken)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user12)))
                .andExpect(status().isNotFound());

        String body = mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user11))
                        .header("X-Queue-Token", queueToken)
                        .contentType("application/json")
                        .content("""
                                {"seatId": 301}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(11))
                .andReturn().getResponse().getContentAsString();
        int reservationId = JsonPath.read(body, "$.reservationId");

        for (String path : List.of(
                "/api/reservations/" + reservationId,
                "/api/reservations/" + reservationId + "/cancel"
        )) {
            var request = path.endsWith("cancel") ? post(path) : get(path);
            mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(user12)))
                    .andExpect(status().isNotFound());
        }

        mockMvc.perform(get("/api/reservations/{id}", reservationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user11)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"));
        mockMvc.perform(post("/api/reservations/{id}/confirm", reservationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user11)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/payments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user12))
                        .header("Idempotency-Key", "jwt-wrong-owner-init-0001")
                        .contentType("application/json")
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));

        String paymentBody = mockMvc.perform(post("/api/payments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user11))
                        .header("Idempotency-Key", "jwt-payment-request-0001")
                        .contentType("application/json")
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andReturn().getResponse().getContentAsString();
        int orderId = JsonPath.read(paymentBody, "$.orderId");

        mockMvc.perform(get("/api/payments/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user12)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
        mockMvc.perform(post("/api/payments/{id}/cancel", orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user12))
                        .header("Idempotency-Key", "jwt-wrong-owner-cancel-01"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
        mockMvc.perform(get("/api/payments/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user11)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paymentStatus").value("CAPTURED"))
                .andExpect(jsonPath("$.refundedAmount").value(0));
    }

    @Test
    @Order(2)
    void rejectsClaimTimeIssuerAudienceAndRoleFailures() throws Exception {
        Instant now = Instant.now();
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", "ticketing:user",
                now.minusSeconds(120), now.minusSeconds(31), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", "ticketing:user",
                now.plusSeconds(31), now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", "ticketing:user",
                now, now.plusSeconds(300), now.plusSeconds(31))));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", "ticketing:user",
                now.minusSeconds(16 * 60), now.plusSeconds(60), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                "https://untrusted.example", AUDIENCE, "stageflow-user-11", "ticketing:user",
                now, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), "another-api", "stageflow-user-11", "ticketing:user",
                now, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "unknown-subject", "ticketing:user",
                now, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", "ticketing:operator",
                now, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", null,
                now, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, new JWTClaimsSet.Builder(
                validClaims("stageflow-user-11", "ticketing:user"))
                .claim(ROLES_CLAIM, List.of("ticketing:user", "ticketing:operator"))
                .build()));
        assertUnauthenticated(signed(OLD_KEY, new JWTClaimsSet.Builder(
                validClaims("stageflow-user-11", "ticketing:user"))
                .claim(ROLES_CLAIM, List.of("ticketing:admin"))
                .build()));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, null, "ticketing:user", now, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), null, "stageflow-user-11", "ticketing:user",
                now, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", "ticketing:user",
                null, now.plusSeconds(300), null)));
        assertUnauthenticated(signed(OLD_KEY, claims(
                ISSUER.issuer(), AUDIENCE, "stageflow-user-11", "ticketing:user",
                now, null, null)));
    }

    @Test
    @Order(3)
    void rejectsAlgorithmConfusionWrongSignatureMissingKidAndMalformedTokens() throws Exception {
        JWTClaimsSet claims = validClaims("stageflow-user-11", "ticketing:user");
        assertUnauthenticated(ISSUER.unsigned(claims));
        assertUnauthenticated(ISSUER.signHmac(claims));
        assertUnauthenticated(ISSUER.signWithKid(UNKNOWN_KEY, OLD_KEY, claims));
        assertUnauthenticated(ISSUER.signWithoutKid(OLD_KEY, claims));
        assertUnauthenticated("not-a-jwt");
        assertUnauthenticated(signed(OLD_KEY, new JWTClaimsSet.Builder(claims)
                .claim("padding", "x".repeat(9000)).build()));
    }

    @Test
    @Order(4)
    void refreshesForNewKeyAndRejectsRemovedKeyAfterCacheExpiry() throws Exception {
        ISSUER.publish(OLD_KEY, NEW_KEY);
        assertAuthenticatedLookup(validToken(NEW_KEY, "stageflow-user-11", "ticketing:user"));
        assertAuthenticatedLookup(validToken(OLD_KEY, "stageflow-user-11", "ticketing:user"));

        ISSUER.publish(NEW_KEY);
        Thread.sleep(600);

        assertUnauthenticated(validToken(OLD_KEY, "stageflow-user-11", "ticketing:user"));
        assertAuthenticatedLookup(validToken(NEW_KEY, "stageflow-user-11", "ticketing:user"));
    }

    @Test
    @Order(5)
    void failsClosedForUnknownKeyAndExpiredCacheDuringJwksOutage() throws Exception {
        assertAuthenticatedLookup(validToken(NEW_KEY, "stageflow-user-11", "ticketing:user"));
        ISSUER.setAvailable(false);
        try {
            assertAuthenticatedLookup(validToken(NEW_KEY, "stageflow-user-11", "ticketing:user"));
            int requestsBefore = ISSUER.requestCount();
            assertUnauthenticated(validToken(UNKNOWN_KEY, "stageflow-user-11", "ticketing:user"));
            assertThat(ISSUER.requestCount() - requestsBefore).isLessThanOrEqualTo(1);
            Thread.sleep(600);
            assertUnauthenticated(validToken(NEW_KEY, "stageflow-user-11", "ticketing:user"));
        } finally {
            ISSUER.setAvailable(true);
        }
    }

    private String enterQueue(String token) throws Exception {
        String body = mockMvc.perform(post("/api/queue/entries")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType("application/json")
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(11))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private void assertAuthenticatedLookup(String token) throws Exception {
        mockMvc.perform(get("/api/queue/entries/nonexistent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound());
    }

    private void assertUnauthenticated(String token) throws Exception {
        mockMvc.perform(get("/api/queue/entries/nonexistent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private String validToken(String keyId, String subject, String role) {
        return signed(keyId, validClaims(subject, role));
    }

    private String signed(String keyId, JWTClaimsSet claims) {
        return ISSUER.sign(keyId, claims);
    }

    private JWTClaimsSet validClaims(String subject, String role) {
        Instant now = Instant.now();
        return claims(ISSUER.issuer(), AUDIENCE, subject, role, now.minusSeconds(1), now.plusSeconds(60), null);
    }

    private JWTClaimsSet claims(
            String issuer,
            String audience,
            String subject,
            String role,
            Instant issuedAt,
            Instant expiresAt,
            Instant notBefore
    ) {
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder();
        if (issuer != null) {
            builder.issuer(issuer);
        }
        if (audience != null) {
            builder.audience(audience);
        }
        if (subject != null) {
            builder.subject(subject);
        }
        if (issuedAt != null) {
            builder.issueTime(Date.from(issuedAt));
        }
        if (expiresAt != null) {
            builder.expirationTime(Date.from(expiresAt));
        }
        if (role != null) {
            builder.claim(ROLES_CLAIM, List.of(role));
        }
        if (notBefore != null) {
            builder.notBeforeTime(Date.from(notBefore));
        }
        return builder.build();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
