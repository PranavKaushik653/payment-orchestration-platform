package com.payments.system.security;

import java.util.Locale;
import java.util.Set;

/** Minimal, NIST-style password rules: length first, no composition theatre beyond one letter and one digit. */
public final class PasswordPolicy {

    private static final Set<String> COMMON = Set.of(
            "password123", "password1234", "1234567890", "12345678910", "qwerty12345", "qwertyuiop1",
            "iloveyou123", "admin12345", "welcome1234", "letmein1234", "abc1234567", "passw0rd123");

    private PasswordPolicy() {}

    /** @return null when acceptable, otherwise a user-facing reason */
    public static String violation(String username, String password) {
        if (password == null || password.length() < 10) return "Password must be at least 10 characters.";
        if (password.length() > 128) return "Password must be at most 128 characters.";
        boolean letter = false, digit = false;
        for (char c : password.toCharArray()) {
            if (Character.isLetter(c)) letter = true;
            if (Character.isDigit(c)) digit = true;
        }
        if (!letter || !digit) return "Password must contain at least one letter and one digit.";
        String lower = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower)) return "That password is too common.";
        if (username != null && !username.isBlank() && lower.contains(username.toLowerCase(Locale.ROOT))) {
            return "Password must not contain your username.";
        }
        return null;
    }
}
