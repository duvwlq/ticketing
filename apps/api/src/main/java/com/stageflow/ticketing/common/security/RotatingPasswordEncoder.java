package com.stageflow.ticketing.common.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

public class RotatingPasswordEncoder implements PasswordEncoder {

    private static final String PREFIX = "{rotation}";
    private static final String DELIMITER = "::";

    private final PasswordEncoder delegate = new BCryptPasswordEncoder();

    @Override
    public String encode(CharSequence rawPassword) {
        return delegate.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (encodedPassword == null) {
            return false;
        }
        if (!encodedPassword.startsWith(PREFIX)) {
            return delegate.matches(rawPassword, encodedPassword);
        }
        String[] hashes = encodedPassword.substring(PREFIX.length()).split(DELIMITER, -1);
        for (String hash : hashes) {
            if (!hash.isBlank() && delegate.matches(rawPassword, hash)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return false;
    }

    public String rotationWindow(String currentHash, String previousHash) {
        if (previousHash == null || previousHash.isBlank()) {
            return currentHash;
        }
        return PREFIX + currentHash + DELIMITER + previousHash;
    }
}
