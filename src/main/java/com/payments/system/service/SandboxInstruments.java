package com.payments.system.service;

import java.util.Set;

/** This gateway is a simulator: only well-known test cards are accepted so real card numbers are never collected. */
public final class SandboxInstruments {

    public static final Set<String> TEST_CARDS = Set.of(
            "4111111111111111",   // success
            "4242424242424242",   // success
            "5555555555554444",   // success (Mastercard)
            "4000000000000002");  // declined: INSUFFICIENT_FUNDS

    private SandboxInstruments() {}

    public static String normalise(String pan) {
        return pan == null ? "" : pan.replaceAll("[\\s-]", "");
    }

    public static boolean isTestCard(String pan) {
        return TEST_CARDS.contains(normalise(pan));
    }

    public static final String CARD_REJECTED_MESSAGE =
            "This is a sandbox: only test cards are accepted (e.g. 4111 1111 1111 1111). Never enter a real card number.";
}
