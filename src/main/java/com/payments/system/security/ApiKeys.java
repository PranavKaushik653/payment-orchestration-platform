package com.payments.system.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * API keys and console tokens are 256-bit random values, so a plain SHA-256 is a sound way to store them:
 * the database never holds a usable credential, and a stolen hash cannot be reversed.
 */
public final class ApiKeys {

    private static final SecureRandom RANDOM = new SecureRandom();

    private ApiKeys() {}

    public static String hash(String secret) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    public static String randomToken(String prefix, int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static String newSecretKey() {
        return randomToken("sk_test_", 32);
    }

    public static String newMerchantId() {
        byte[] b = new byte[6];
        RANDOM.nextBytes(b);
        return "merch_" + HexFormat.of().formatHex(b);
    }

    public static String newPublicKey() {
        return randomToken("pk_test_", 16);
    }

    public static String newWebhookSecret() {
        return randomToken("whsec_", 32);
    }

    /** Non-secret display prefix, e.g. "sk_test_AbCd1234". */
    public static String prefix(String key) {
        return key.length() <= 16 ? key : key.substring(0, 16);
    }
}
