package org.chatsim.admin.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.chatsim.common.security.Tokens;

public final class AdminAuth {

    private static final String ATTR_USER = "admin.user";
    private static final String ATTR_CSRF = "admin.csrf";

    private AdminAuth() {}

    public static AdminUser user(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s == null ? null : (AdminUser) s.getAttribute(ATTR_USER);
    }

    public static String csrf(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s == null ? null : (String) s.getAttribute(ATTR_CSRF);
    }

    /** Fresh HTTP session (prevents session fixation) with the admin and a CSRF token. */
    public static void login(HttpServletRequest req, AdminUser user) {
        HttpSession old = req.getSession(false);
        if (old != null) old.invalidate();
        HttpSession s = req.getSession(true);
        s.setAttribute(ATTR_USER, user);
        s.setAttribute(ATTR_CSRF, Tokens.random(24));
    }

    public static void logout(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        if (s != null) s.invalidate();
    }
}
