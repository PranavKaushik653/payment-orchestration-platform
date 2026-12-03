package com.payments.system.security;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;

/**
 * SSRF guard for merchant-supplied webhook URLs. Pure JDK so it can be unit-tested without Spring.
 * Rejects non-https URLs, embedded credentials, and any host that resolves to a loopback, private,
 * link-local (cloud metadata), CGNAT, multicast or otherwise reserved address.
 */
public final class WebhookUrlValidator {

    private final boolean allowHttp;
    private final boolean allowPrivateHosts;
    private final List<String> allowedHosts;

    public WebhookUrlValidator(boolean allowHttp, boolean allowPrivateHosts, List<String> allowedHosts) {
        this.allowHttp = allowHttp;
        this.allowPrivateHosts = allowPrivateHosts;
        this.allowedHosts = allowedHosts == null ? List.of() : allowedHosts.stream()
                .map(h -> h.trim().toLowerCase(Locale.ROOT)).filter(h -> !h.isEmpty()).toList();
    }

    /** @throws IllegalArgumentException with a safe, user-facing message when the URL is not acceptable */
    public void validate(String raw) {
        if (raw == null || raw.isBlank()) throw bad("Webhook URL is empty.");
        URI uri;
        try {
            uri = new URI(raw.trim());
        } catch (URISyntaxException e) {
            throw bad("Webhook URL is not a valid URL.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("https") || (allowHttp && scheme.equals("http")))) {
            throw bad(allowHttp ? "Webhook URL must start with http:// or https://." : "Webhook URL must use https.");
        }
        if (uri.getRawUserInfo() != null) throw bad("Webhook URL must not contain credentials.");
        String host = uri.getHost();
        if (host == null || host.isBlank()) throw bad("Webhook URL must include a host name.");
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);

        if (!allowedHosts.isEmpty() && !onAllowlist(host)) throw bad("Webhook host is not on the allowlist.");
        if (allowPrivateHosts) return;

        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal") || host.endsWith(".lan")) {
            throw bad("Webhook URL points to a private or reserved address.");
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw bad("Webhook host cannot be resolved.");
        }
        for (InetAddress a : addresses) {
            if (isBlockedAddress(a)) throw bad("Webhook URL points to a private or reserved address.");
        }
    }

    public static boolean isBlockedAddress(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (b.length == 4) {
            return blockedV4(b[0] & 0xff, b[1] & 0xff, b[2] & 0xff);
        }
        if (b.length == 16) {
            if ((b[0] & 0xfe) == 0xfc) return true;                                  // fc00::/7 unique-local
            if ((b[0] & 0xff) == 0x20 && (b[1] & 0xff) == 0x02) return true;         // 2002::/16 6to4
            if ((b[0] & 0xff) == 0x20 && (b[1] & 0xff) == 0x01 && b[2] == 0 && b[3] == 0) return true; // Teredo
            // 64:ff9b::/96 NAT64 embeds an IPv4 address in the last 4 bytes
            if (b[0] == 0x00 && (b[1] & 0xff) == 0x64 && (b[2] & 0xff) == 0xff && (b[3] & 0xff) == 0x9b) {
                boolean zeros = true;
                for (int i = 4; i < 12; i++) if (b[i] != 0) zeros = false;
                if (zeros) {
                    try {
                        // re-check the embedded IPv4 address with the full rule set (loopback, private, ...)
                        return isBlockedAddress(InetAddress.getByAddress(new byte[]{b[12], b[13], b[14], b[15]}));
                    } catch (UnknownHostException e) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean blockedV4(int b0, int b1, int b2) {
        if (b0 == 0) return true;                                   // 0.0.0.0/8
        if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;        // 100.64.0.0/10 CGNAT
        if (b0 == 192 && b1 == 0 && b2 == 0) return true;           // 192.0.0.0/24
        if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;       // 198.18.0.0/15 benchmarking
        return b0 >= 240;                                           // 240.0.0.0/4 reserved + broadcast
    }

    private boolean onAllowlist(String host) {
        for (String allowed : allowedHosts) {
            if (host.equals(allowed) || host.endsWith("." + allowed)) return true;
        }
        return false;
    }

    private static IllegalArgumentException bad(String message) {
        return new IllegalArgumentException(message);
    }
}
