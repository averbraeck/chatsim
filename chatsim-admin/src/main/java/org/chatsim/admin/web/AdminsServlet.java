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

/** /admins: list of organiser accounts, add one, change your own password, remove another one. */
public class AdminsServlet extends AdminServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        req.setAttribute("admins", Web.svc(req).accounts.list());
        req.setAttribute("meId", AdminAuth.user(req).id());
        Web.view(req, resp, "admins");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        AdminUser me = AdminAuth.user(req);
        switch (Web.p(req, "action")) {
            case "add" -> {
                String username = Web.p(req, "username");
                String password = req.getParameter("password") == null ? "" : req.getParameter("password");
                if (!username.matches("[A-Za-z0-9._-]{3,50}")) throw new IllegalArgumentException("Username: 3-50 characters (letters, digits, . _ -)");
                checkPassword(password);
                if (!s.accounts.create(username, PasswordHasher.hash(password))) throw new IllegalArgumentException("That username exists already");
                Web.flash(req, "Admin '" + username + "' added.");
            }
            case "password" -> {
                String current = req.getParameter("current") == null ? "" : req.getParameter("current");
                String next = req.getParameter("password") == null ? "" : req.getParameter("password");
                Account a = s.accounts.get(me.id());
                if (a == null || !PasswordHasher.verify(current, a.passwordHash())) throw new IllegalArgumentException("Your current password is wrong");
                checkPassword(next);
                s.accounts.updateHash(me.id(), PasswordHasher.hash(next));
                Web.flash(req, "Password changed.");
            }
            case "delete" -> {
                long id = Web.id(Web.p(req, "id"));
                if (id == me.id()) throw new IllegalArgumentException("You cannot remove your own account");
                s.accounts.delete(id);
                Web.flash(req, "Admin removed.");
            }
            default -> throw new HttpError(400, "Unknown action");
        }
        Web.redirect(req, resp, "/admins");
    }

    private static void checkPassword(String p) {
        if (p.length() < 10 || p.length() > 72) throw new IllegalArgumentException("The password must be 10-72 characters");
    }
}
