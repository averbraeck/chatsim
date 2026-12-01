package org.chatsim.common.security;

import at.favre.lib.crypto.bcrypt.BCrypt;

/** BCrypt hashing for passwords. (Messages are plaintext by design; passwords are not.) */
public final class PasswordHasher {

    private static final int COST = 10;

    private PasswordHasher() {}

    public static String hash(String password) {
        return BCrypt.withDefaults().hashToString(COST, password.toCharArray());
    }

    public static boolean verify(String password, String hash) {
        if (password == null || hash == null) return false;
        return BCrypt.verifyer().verify(password.toCharArray(), hash).verified;
    }
}
