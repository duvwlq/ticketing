package com.stageflow.ticketing.common.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "ticketing.transport.enforcement-enabled=true",
        "ticketing.transport.trusted-proxy-cidrs=10.20.0.0/16",
        "ticketing.transport.allowed-hosts=api.stageflow.test"
})
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "identity-harness"})
class SecureTransportApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FilterRegistrationBean<SecureTransportFilter> filterRegistration;

    @Test
    void registersTransportFilterOnlyInsideSecurityChain() {
        assertThat(filterRegistration.isEnabled()).isFalse();
    }

    @Test
    void rejectsPlainHttpBeforeReachingPublicEndpoint() throws Exception {
        mockMvc.perform(remote(get("/api/health"), "203.0.113.10")
                        .header("Host", "api.stageflow.test"))
                .andExpect(status().isUpgradeRequired())
                .andExpect(jsonPath("$.code").value("HTTPS_REQUIRED"));
    }

    @Test
    void ignoresSpoofedForwardedHttpsFromUntrustedPeer() throws Exception {
        mockMvc.perform(remote(get("/api/health"), "203.0.113.10")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "api.stageflow.test"))
                .andExpect(status().isUpgradeRequired())
                .andExpect(jsonPath("$.code").value("HTTPS_REQUIRED"));
    }

    @Test
    void acceptsExactHttpsMetadataOnlyFromTrustedProxy() throws Exception {
        mockMvc.perform(remote(get("/api/health"), "10.20.1.15")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "api.stageflow.test"))
                .andExpect(status().isOk())
                .andExpect(header().string("Strict-Transport-Security",
                        SecureTransportFilter.HSTS_VALUE));
    }

    @Test
    void rejectsUnknownAndMultiValueForwardedHost() throws Exception {
        for (String host : new String[] {"attacker.example", "api.stageflow.test, attacker.example"}) {
            mockMvc.perform(remote(get("/api/health"), "10.20.1.15")
                            .header("X-Forwarded-Proto", "https")
                            .header("X-Forwarded-Host", host))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_HOST"));
        }
    }

    @Test
    void rejectsAmbiguousForwardedProtocol() throws Exception {
        mockMvc.perform(remote(get("/api/health"), "10.20.1.15")
                        .header("X-Forwarded-Proto", "https,http")
                        .header("X-Forwarded-Host", "api.stageflow.test"))
                .andExpect(status().isUpgradeRequired())
                .andExpect(jsonPath("$.code").value("HTTPS_REQUIRED"));
    }

    @Test
    void acceptsDirectTlsOnlyForAllowedHost() throws Exception {
        mockMvc.perform(get("/api/health")
                        .secure(true)
                        .header("Host", "api.stageflow.test:443"))
                .andExpect(status().isOk())
                .andExpect(header().string("Strict-Transport-Security",
                        SecureTransportFilter.HSTS_VALUE));
    }

    private MockHttpServletRequestBuilder remote(
            MockHttpServletRequestBuilder request,
            String remoteAddress
    ) {
        return request.with(mockRequest -> {
            mockRequest.setRemoteAddr(remoteAddress);
            return mockRequest;
        });
    }
}
