package org.chatsim.chat.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.chatsim.common.security.Tokens;

public final class Auth {

    public static final String ATTR_USER = "chatsim.user";
    public static final String ATTR_CSRF = "chatsim.csrf";
    public static final String ATTR_CHECKED = "chatsim.checkedAt";

    private Auth() {}

    public static SessionUser user(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s == null ? null : (SessionUser) s.getAttribute(ATTR_USER);
    }

    public static String csrf(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s == null ? null : (String) s.getAttribute(ATTR_CSRF);
    }

    /** Starts a fresh HTTP session (prevents session fixation) and stores the user + CSRF token. */
    public static void login(HttpServletRequest req, SessionUser user) {
        HttpSession old = req.getSession(false);
        if (old != null) old.invalidate();
        HttpSession s = req.getSession(true);
        s.setAttribute(ATTR_USER, user);
        s.setAttribute(ATTR_CSRF, Tokens.random(24));
        s.setAttribute(ATTR_CHECKED, System.currentTimeMillis());
    }

    /** E.g. after the display name changed. */
    public static void update(HttpServletRequest req, SessionUser user) {
        HttpSession s = req.getSession(false);
        if (s != null) s.setAttribute(ATTR_USER, user);
    }

    public static void logout(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        if (s != null) s.invalidate();
    }
}
