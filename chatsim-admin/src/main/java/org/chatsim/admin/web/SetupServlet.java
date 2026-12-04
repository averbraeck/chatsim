package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.auth.AdminAuth;
import org.chatsim.admin.auth.AdminUser;
import org.chatsim.common.security.PasswordHasher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** First run only: creates the first admin account while the admins table is empty. */
public class SetupServlet extends AdminServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        if (s.accounts.count() > 0) { Web.redirect(req, resp, "/login"); return; }
        show(req, resp, s, null);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        if (s.accounts.count() > 0) { Web.redirect(req, resp, "/login"); return; }

        String username = Web.p(req, "username");
        String password = req.getParameter("password") == null ? "" : req.getParameter("password");
        String confirm = req.getParameter("confirm") == null ? "" : req.getParameter("confirm");
        String key = req.getParameter("setupKey") == null ? "" : req.getParameter("setupKey");

        String error = null;
        if (!s.setupKey.isEmpty() && !MessageDigest.isEqual(s.setupKey.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
            error = "The setup key is wrong.";
        } else if (!username.matches("[A-Za-z0-9._-]{3,50}")) {
            error = "Username: 3-50 characters (letters, digits, . _ -).";
        } else if (password.length() < 10 || password.length() > 72) {
            error = "The password must be 10-72 characters.";
        } else if (!password.equals(confirm)) {
            error = "The passwords do not match.";
        }
        if (error != null) { resp.setStatus(400); show(req, resp, s, error); return; }

        Long id = s.accounts.createFirst(username, PasswordHasher.hash(password));
        if (id == null) { Web.redirect(req, resp, "/login"); return; }
        AdminAuth.login(req, new AdminUser(id, username));
        Web.flash(req, "Welcome! Create your first game session below.");
        Web.redirect(req, resp, "/");
    }

    private void show(HttpServletRequest req, HttpServletResponse resp, AdminServices s, String error) throws ServletException, IOException {
        req.setAttribute("needKey", !s.setupKey.isEmpty());
        req.setAttribute("error", error);
        Web.view(req, resp, "setup");
    }
}
