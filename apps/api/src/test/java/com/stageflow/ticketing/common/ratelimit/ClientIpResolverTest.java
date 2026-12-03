package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.common.transport.SecureTransportProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpResolverTest {

    @Test
    void ignoresForwardedAddressFromUntrustedPeer() {
        ClientIpResolver resolver = resolver(List.of("10.0.0.0/8"));
        MockHttpServletRequest request = request("203.0.113.10", "198.51.100.7");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.10");
    }

    @Test
    void acceptsOnlySingleCanonicalAddressFromTrustedPeer() {
        ClientIpResolver resolver = resolver(List.of("10.0.0.0/8"));

        assertThat(resolver.resolve(request("10.1.2.3", "198.51.100.7")))
                .isEqualTo("198.51.100.7");
        assertThat(resolver.resolve(request("10.1.2.3", "198.51.100.7, 10.1.2.3")))
                .isEqualTo("10.1.2.3");
        assertThat(resolver.resolve(request("10.1.2.3", "client.example")))
                .isEqualTo("10.1.2.3");
    }

    private ClientIpResolver resolver(List<String> trustedCidrs) {
        SecureTransportProperties properties = new SecureTransportProperties();
        properties.setTrustedProxyCidrs(trustedCidrs);
        return new ClientIpResolver(properties);
    }

    private MockHttpServletRequest request(String remoteAddress, String forwarded) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddress);
        request.addHeader("X-Forwarded-For", forwarded);
        return request;
    }
}
