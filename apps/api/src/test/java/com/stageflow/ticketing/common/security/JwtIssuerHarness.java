package com.stageflow.ticketing.common.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

final class JwtIssuerHarness implements AutoCloseable {

    private final Map<String, RSAKey> keys = new ConcurrentHashMap<>();
    private final AtomicReference<String> jwks = new AtomicReference<>();
    private final AtomicBoolean available = new AtomicBoolean(true);
    private final AtomicInteger requests = new AtomicInteger();
    private final HttpServer server;
    private final String issuer;

    JwtIssuerHarness(String... keyIds) {
        Arrays.stream(keyIds).forEach(keyId -> keys.put(keyId, generateKey(keyId)));
        server = createServer();
        issuer = "http://127.0.0.1:" + server.getAddress().getPort();
        server.start();
    }

    String issuer() {
        return issuer;
    }

    String jwksUri() {
        return issuer + "/jwks";
    }

    RSAKey key(String keyId) {
        RSAKey key = keys.get(keyId);
        if (key == null) {
            throw new IllegalArgumentException("Unknown harness key");
        }
        return key;
    }

    void publish(String... keyIds) {
        var publicKeys = Arrays.stream(keyIds)
                .map(this::key)
                .map(RSAKey::toPublicJWK)
                .map(JWK.class::cast)
                .toList();
        jwks.set(new JWKSet(publicKeys).toString());
    }

    void setAvailable(boolean value) {
        available.set(value);
    }

    int requestCount() {
        return requests.get();
    }

    String sign(String keyId, JWTClaimsSet claims) {
        return signWithKid(keyId, keyId, claims);
    }

    String signWithKid(String signingKeyId, String headerKeyId, JWTClaimsSet claims) {
        try {
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(headerKeyId).build(),
                    claims
            );
            jwt.sign(new RSASSASigner(key(signingKeyId)));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Could not create harness token", exception);
        }
    }

    String signWithoutKid(String keyId, JWTClaimsSet claims) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
            jwt.sign(new RSASSASigner(key(keyId)));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Could not create harness token", exception);
        }
    }

    String signHmac(JWTClaimsSet claims) {
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Could not create harness token", exception);
        }
    }

    String unsigned(JWTClaimsSet claims) {
        return new PlainJWT(claims).serialize();
    }

    @Override
    public void close() {
        server.stop(0);
        jwks.set("");
        keys.clear();
    }

    private RSAKey generateKey(String keyId) {
        try {
            return new RSAKeyGenerator(2048).keyID(keyId).generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Could not create harness key", exception);
        }
    }

    private HttpServer createServer() {
        try {
            HttpServer httpServer = HttpServer.create(
                    new InetSocketAddress(InetAddress.getLoopbackAddress(), 0),
                    0
            );
            httpServer.createContext("/jwks", this::serveJwks);
            return httpServer;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not create harness issuer", exception);
        }
    }

    private void serveJwks(HttpExchange exchange) throws IOException {
        requests.incrementAndGet();
        if (!available.get()) {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
            return;
        }
        byte[] body = jwks.get().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
