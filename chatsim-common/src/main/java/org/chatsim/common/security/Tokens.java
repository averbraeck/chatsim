package org.chatsim.common.security;

import java.security.SecureRandom;
import java.util.Base64;

/** Random tokens (QR login) and human-friendly generated passwords. */
public final class Tokens {

    private static final SecureRandom RNG = new SecureRandom();
    // No 0/O, 1/l/I: generated passwords get read from paper cards.
    private static final String READABLE = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private Tokens() {}

    /** URL-safe token with {@code bytes} bytes of entropy (24 bytes -> 32 characters). */
    public static String random(int bytes) {
        byte[] b = new byte[bytes];
        RNG.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static String readablePassword(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) sb.append(READABLE.charAt(RNG.nextInt(READABLE.length())));
        return sb.toString();
    }
}
