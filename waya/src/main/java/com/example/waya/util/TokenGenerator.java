package com.example.waya.util;

import java.security.SecureRandom;
import java.util.Base64;

/** Unguessable 128+ bit random tokens for edit/view trip access (PRD section 12). */
public final class TokenGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    private TokenGenerator() {
    }

    public static String generate() {
        byte[] bytes = new byte[20]; // 160 bits
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
