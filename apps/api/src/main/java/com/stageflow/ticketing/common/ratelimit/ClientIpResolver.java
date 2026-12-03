package com.stageflow.ticketing.common.ratelimit;

import com.stageflow.ticketing.common.transport.SecureTransportProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {

    private final SecureTransportProperties transport;

    public ClientIpResolver(SecureTransportProperties transport) {
        this.transport = transport;
    }

    public String resolve(HttpServletRequest request) {
        String peer = canonicalAddress(request.getRemoteAddr());
        if (!isTrustedProxy(peer)) {
            return peer;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank() || forwarded.contains(",")
                || !forwarded.equals(forwarded.trim())) {
            return peer;
        }
        String canonical = canonicalAddress(forwarded);
        return "unknown".equals(canonical) ? peer : canonical;
    }

    private boolean isTrustedProxy(String peer) {
        if ("unknown".equals(peer)) {
            return false;
        }
        return transport.getTrustedProxyCidrs().stream()
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .anyMatch(cidr -> matches(cidr, peer));
    }

    private boolean matches(String cidr, String peer) {
        try {
            return new IpAddressMatcher(cidr).matches(peer);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private String canonicalAddress(String value) {
        if (value == null || value.isBlank() || value.contains("%")) {
            return "unknown";
        }
        String candidate = value.trim();
        if (!candidate.matches("[0-9.]+") && !candidate.matches("[0-9a-fA-F:]+")) {
            return "unknown";
        }
        try {
            return InetAddress.getByName(candidate).getHostAddress();
        } catch (UnknownHostException exception) {
            return "unknown";
        }
    }
}
