package org.chatsim.chat.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.repo.UserRepository.LoginRow;
import org.chatsim.chat.service.ChatServices;

import java.io.IOException;
import java.util.regex.Pattern;

/** Shared by the password and the QR login servlets. */
final class LoginSupport {

    static final String COOKIE_CODE = "chatsim_code";
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{1,20}");

    private LoginSupport() {}

    static boolean validCode(String s) {
        return s != null && CODE.matcher(s).matches();
    }

    static String codeCookie(HttpServletRequest req) {
        Cookie[] cookies = req.getCookies();
        if (cookies == null) return null;
        for (Cookie c : cookies) if (COOKIE_CODE.equals(c.getName()) && validCode(c.getValue())) return c.getValue();
        return null;
    }

    /** Establishes the session, updates last_login_at, writes the audit row, remembers the session code, redirects. */
    static void complete(HttpServletRequest req, HttpServletResponse resp, ChatServices s, LoginRow row, String event)
            throws IOException {
        Auth.login(req, new SessionUser(row.userId(), row.sessionId(), row.sessionCode(), row.username(), row.displayName()));
        s.users.touchLogin(row.userId());
        s.audit.log(row.sessionId(), row.userId(), row.username(), event, req.getRemoteAddr(), req.getHeader("User-Agent"));

        Cookie c = new Cookie(COOKIE_CODE, row.sessionCode());
        c.setPath(req.getContextPath().isEmpty() ? "/" : req.getContextPath());
        c.setMaxAge(365 * 24 * 3600);
        c.setHttpOnly(true);
        resp.addCookie(c);
        resp.sendRedirect(req.getContextPath() + "/");
    }
}
