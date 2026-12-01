package org.chatsim.chat.auth;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.chatsim.chat.service.ChatServices;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

/**
 * Gate in front of everything except login, QR login, health and static files:
 *  - requires a logged-in player (re-checked against the DB every 30 s: deactivated user / closed session = out)
 *  - CSRF token header on unsafe methods for /api, /upload, /logout
 *  - basic security headers
 */
public class AuthFilter implements Filter {

    private static final Set<String> PUBLIC =
            Set.of("/login", "/qr", "/health", "/manifest.webmanifest", "/favicon.ico", "/sw.js");
    private static final long RECHECK_MILLIS = 30_000;

    private ServletContext ctx;

    @Override
    public void init(FilterConfig config) {
        this.ctx = config.getServletContext();
    }

    @Override
    public void doFilter(ServletRequest rq, ServletResponse rs, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) rq;
        HttpServletResponse resp = (HttpServletResponse) rs;
        String path = req.getServletPath() + (req.getPathInfo() == null ? "" : req.getPathInfo());

        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Referrer-Policy", "same-origin");
        // The UI uses only same-origin scripts/styles (no inline code). Jitsi/WebRTC later: add its host to frame-src.
        resp.setHeader("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self'; "
                + "img-src 'self' data: blob:; media-src 'self' blob:; connect-src 'self' ws: wss:; "
                + "frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'");

        if (PUBLIC.contains(path) || path.startsWith("/static/")) {
            chain.doFilter(rq, rs);
            return;
        }

        SessionUser user = Auth.user(req);
        if (user != null && !stillAllowed(req, user)) {
            Auth.logout(req);
            user = null;
        }
        if (user == null) {
            deny(req, resp, path);
            return;
        }
        if (isUnsafe(req.getMethod()) && !csrfOk(req, path)) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Bad CSRF token");
            return;
        }
        chain.doFilter(rq, rs);
    }

    private boolean stillAllowed(HttpServletRequest req, SessionUser user) {
        HttpSession s = req.getSession(false);
        if (s == null) return false;
        Long last = (Long) s.getAttribute(Auth.ATTR_CHECKED);
        long now = System.currentTimeMillis();
        if (last != null && now - last < RECHECK_MILLIS) return true;
        boolean ok = ChatServices.get(ctx).users.isAllowed(user.userId());
        if (ok) s.setAttribute(Auth.ATTR_CHECKED, now);
        return ok;
    }

    private static boolean isUnsafe(String method) {
        return !(method.equals("GET") || method.equals("HEAD") || method.equals("OPTIONS"));
    }

    private static boolean csrfOk(HttpServletRequest req, String path) {
        String expected = Auth.csrf(req);
        String sent = req.getHeader("X-CSRF-Token");
        if (sent == null && path.equals("/logout")) sent = req.getParameter("csrf");
        return expected != null && sent != null
                && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sent.getBytes(StandardCharsets.UTF_8));
    }

    private void deny(HttpServletRequest req, HttpServletResponse resp, String path) throws IOException {
        if (path.startsWith("/api/") || path.startsWith("/upload/") || path.startsWith("/media/") || path.equals("/ws")) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        } else {
            resp.sendRedirect(req.getContextPath() + "/login");
        }
    }
}
