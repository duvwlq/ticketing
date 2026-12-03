package com.stageflow.ticketing.common.security;

import com.stageflow.ticketing.common.security.jwt.IdentityProviderProperties;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "demo", "jwt-harness"})
@TestPropertySource(properties = {
        "ticketing.identity.issuer-uri=https://issuer.stageflow.test",
        "ticketing.identity.jwk-set-uri=https://issuer.stageflow.test/jwks"
})
class JwtRouteContractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void stubTokens() {
        when(jwtDecoder.decode("user-token"))
                .thenReturn(jwt("user-token", "stageflow-user-11", "ticketing:user"));
        when(jwtDecoder.decode("operator-token"))
                .thenReturn(jwt("operator-token", "stageflow-operator", "ticketing:operator"));
        when(jwtDecoder.decode("unknown-token"))
                .thenReturn(jwt("unknown-token", "unknown-subject", "ticketing:user"));
        when(jwtDecoder.decode("invalid-token")).thenThrow(new BadJwtException("invalid"));
    }

    @Test
    void rejectsBasicAndInvalidBearerBeforeApplicationServices() throws Exception {
        mockMvc.perform(post("/api/queue/entries")
                        .with(httpBasic("user11", "stageflow-user")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        assertUnauthenticated("invalid-token");
        assertUnauthenticated("unknown-token");
    }

    @Test
    void mapsUserSubjectAndPreservesUserOperatorBoundary() throws Exception {
        mockMvc.perform(post("/api/queue/entries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(11));

        mockMvc.perform(post("/api/demo/events/1/admit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/demo/events/1/admit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer operator-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/queue/entries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer operator-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    private void assertUnauthenticated(String token) throws Exception {
        mockMvc.perform(post("/api/queue/entries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private Jwt jwt(String tokenValue, String subject, String role) {
        Instant now = Instant.now();
        return new Jwt(
                tokenValue,
                now.minusSeconds(5),
                now.plusSeconds(300),
                Map.of("alg", "RS256", "kid", "test-key"),
                Map.of(
                        "iss", "https://issuer.stageflow.test",
                        "aud", List.of("stageflow-ticketing-api"),
                        "sub", subject,
                        "iat", now.minusSeconds(5),
                        "exp", now.plusSeconds(300),
                        "https://stageflow.dev/roles", List.of(role)
                )
        );
    }
}
