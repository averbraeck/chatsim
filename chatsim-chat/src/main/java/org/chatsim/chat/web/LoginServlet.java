package org.chatsim.chat.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.repo.UserRepository.LoginRow;
import org.chatsim.chat.service.ChatServices;
import org.chatsim.common.security.PasswordHasher;

import java.io.IOException;

/** GET /login (form, optional ?s=SESSIONCODE) and POST /login (session code + username + password). */
public class LoginServlet extends HttpServlet {

    // Verified against when the user does not exist, so response time does not reveal valid usernames.
    private static final String DUMMY_HASH = PasswordHasher.hash("not-a-real-password");

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (Auth.user(req) != null) {
            resp.sendRedirect(req.getContextPath() + "/");
            return;
        }
        String code = req.getParameter("s");
        if (!LoginSupport.validCode(code)) code = LoginSupport.codeCookie(req);
        show(req, resp, code == null ? "" : code, "", null);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ChatServices s = ChatServices.get(getServletContext());
        String code = trim(req.getParameter("code"));
        String username = trim(req.getParameter("username"));
        String password = req.getParameter("password") == null ? "" : req.getParameter("password");

        String ip = req.getRemoteAddr();
        String key = (code + "|" + username).toLowerCase();
        if (s.throttle.blocked("ip:" + ip, 40) || s.throttle.blocked(key, 8)) {
            resp.setStatus(429);
            show(req, resp, code, username, "Too many attempts. Please wait a few minutes.");
            return;
        }

        LoginRow row = (code.isEmpty() || username.isEmpty()) ? null : s.users.findForLogin(code, username);
        boolean ok;
        if (row == null) {
            PasswordHasher.verify(password, DUMMY_HASH);
            ok = false;
        } else {
            ok = PasswordHasher.verify(password, row.passwordHash()) && row.mayLogin();
        }

        if (!ok) {
            s.throttle.fail("ip:" + ip);
            s.throttle.fail(key);
            s.audit.log(row == null ? null : row.sessionId(), row == null ? null : row.userId(), username,
                    "login_failed", ip, req.getHeader("User-Agent"));
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            show(req, resp, code, username, "Wrong session code, username or password.");
            return;
        }
        s.throttle.clear(key);
        LoginSupport.complete(req, resp, s, row, "login_password");
    }

    private void show(HttpServletRequest req, HttpServletResponse resp, String code, String username, String error)
            throws ServletException, IOException {
        ChatServices.get(getServletContext()).decorate(req);
        req.setAttribute("code", code);
        req.setAttribute("username", username);
        req.setAttribute("error", error);
        req.getRequestDispatcher("/WEB-INF/jsp/login.jsp").forward(req, resp);
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
