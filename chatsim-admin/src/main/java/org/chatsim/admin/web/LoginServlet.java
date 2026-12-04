package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.auth.AdminAuth;
import org.chatsim.admin.auth.AdminUser;
import org.chatsim.admin.repo.AccountRepo.Account;
import org.chatsim.common.security.PasswordHasher;

import java.io.IOException;

public class LoginServlet extends AdminServlet {

    private static final String DUMMY_HASH = PasswordHasher.hash("not-a-real-password");

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        if (AdminAuth.user(req) != null) { Web.redirect(req, resp, "/"); return; }
        if (s.accounts.count() == 0) { Web.redirect(req, resp, "/setup"); return; }
        Web.view(req, resp, "login");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        String username = Web.p(req, "username");
        String password = req.getParameter("password") == null ? "" : req.getParameter("password");
        String ip = req.getRemoteAddr();
        String key = "admin:" + username.toLowerCase();

        if (s.throttle.blocked("ip:" + ip, 30) || s.throttle.blocked(key, 6)) {
            req.setAttribute("error", "Too many attempts. Please wait a few minutes.");
            resp.setStatus(429);
            Web.view(req, resp, "login");
            return;
        }
        Account a = username.isEmpty() ? null : s.accounts.find(username);
        boolean ok;
        if (a == null) { PasswordHasher.verify(password, DUMMY_HASH); ok = false; }
        else ok = PasswordHasher.verify(password, a.passwordHash());

        if (!ok) {
            s.throttle.fail("ip:" + ip);
            s.throttle.fail(key);
            req.setAttribute("error", "Wrong username or password.");
            resp.setStatus(401);
            Web.view(req, resp, "login");
            return;
        }
        s.throttle.clear(key);
        AdminAuth.login(req, new AdminUser(a.id(), a.username()));
        Web.redirect(req, resp, "/");
    }
}
