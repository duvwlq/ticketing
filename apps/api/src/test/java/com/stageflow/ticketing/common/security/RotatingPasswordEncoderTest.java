package com.stageflow.ticketing.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RotatingPasswordEncoderTest {

    private final RotatingPasswordEncoder encoder = new RotatingPasswordEncoder();

    @Test
    void acceptsCurrentAndPreviousCredentialsOnlyDuringRotationWindow() {
        String currentHash = encoder.encode("current-credential");
        String previousHash = encoder.encode("previous-credential");
        String rotationWindow = encoder.rotationWindow(currentHash, previousHash);

        assertThat(encoder.matches("current-credential", rotationWindow)).isTrue();
        assertThat(encoder.matches("previous-credential", rotationWindow)).isTrue();
        assertThat(encoder.matches("unknown-credential", rotationWindow)).isFalse();
    }

    @Test
    void rejectsPreviousCredentialAfterRevocation() {
        String currentHash = encoder.encode("current-credential");
        String previousHash = encoder.encode("previous-credential");

        assertThat(encoder.matches("previous-credential",
                encoder.rotationWindow(currentHash, previousHash))).isTrue();
        assertThat(encoder.matches("previous-credential",
                encoder.rotationWindow(currentHash, ""))).isFalse();
        assertThat(encoder.matches("current-credential",
                encoder.rotationWindow(currentHash, ""))).isTrue();
    }
}
