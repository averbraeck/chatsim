package org.chatsim.admin.auth;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

/**
 * Everything except /login, /setup, /health and /static/* needs a logged-in admin; every POST needs the
 * session's CSRF token (form field "csrf"). Sends security headers; the pages use no inline scripts or styles.
 */
public class AdminAuthFilter implements Filter {

    private static final Set<String> PUBLIC = Set.of("/login", "/setup", "/health");

    private ServletContext ctx;

    @Override
    public void init(FilterConfig config) {
        this.ctx = config.getServletContext();
    }

    @Override
    public void doFilter(ServletRequest rq, ServletResponse rs, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) rq;
        HttpServletResponse resp = (HttpServletResponse) rs;
        String path = req.getServletPath() + (req.getPathInfo() == null ? "" : req.getPathInfo());

        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Referrer-Policy", "same-origin");
        resp.setHeader("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self'; "
                + "img-src 'self' data:; frame-ancestors 'none'; form-action 'self'; base-uri 'none'; object-src 'none'");

        if (PUBLIC.contains(path) || path.startsWith("/static/")) {
            chain.doFilter(rq, rs);
            return;
        }
        if (AdminAuth.user(req) == null) {
            boolean noAdminsYet = AdminServices.get(ctx).accounts.count() == 0;
            resp.sendRedirect(req.getContextPath() + (noAdminsYet ? "/setup" : "/login"));
            return;
        }
        if (req.getMethod().equals("POST")) {
            String expected = AdminAuth.csrf(req);
            String sent = req.getParameter("csrf");
            if (expected == null || sent == null || !MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8), sent.getBytes(StandardCharsets.UTF_8))) {
                resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Bad or missing CSRF token. Reload the page and try again.");
                return;
            }
        }
        chain.doFilter(rq, rs);
    }
}
