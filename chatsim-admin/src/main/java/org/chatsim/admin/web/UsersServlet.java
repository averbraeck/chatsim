package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.util.Rows;
import org.chatsim.admin.util.Slug;
import org.chatsim.common.security.PasswordHasher;
import org.chatsim.common.security.Tokens;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 *  GET  /users/{sid}                      list + create forms
 *  POST /users/{sid}/create | bulk
 *  GET  /users/{sid}/{uid}                one user
 *  POST /users/{sid}/{uid}/update | password | qr
 * Passwords are stored as BCrypt hashes only; a generated password is shown once, on the result page.
 */
public class UsersServlet extends AdminServlet {

    private static final int MAX_BULK_LINES = 500;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String[] p = Web.segments(req);
        if (p.length == 1) {
            showList(req, resp, Web.id(p[0]), "", List.of());
        } else if (p.length == 2) {
            long sid = Web.id(p[0]);
            Web.session(req, sid);
            Map<String, Object> u = Web.svc(req).users.get(sid, Web.id(p[1]));
            if (u == null) throw new HttpError(404, "Unknown user");
            req.setAttribute("u", u);
            Web.view(req, resp, "user");
        } else {
            throw new HttpError(404, "Not found");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        String[] p = Web.segments(req);
        if (p.length < 2) throw new HttpError(404, "Not found");
        long sid = Web.id(p[0]);
        Web.session(req, sid);

        if (p.length == 2 && p[1].equals("create")) { create(req, resp, s, sid); return; }
        if (p.length == 2 && p[1].equals("bulk")) { bulk(req, resp, s, sid); return; }
        if (p.length != 3) throw new HttpError(404, "Not found");

        long uid = Web.id(p[1]);
        Map<String, Object> u = s.users.get(sid, uid);
        if (u == null) throw new HttpError(404, "Unknown user");
        switch (p[2]) {
            case "update" -> {
                String name = Web.p(req, "displayName");
                String about = Web.p(req, "about");
                checkName(name, about);
                s.users.update(sid, uid, name, about, Web.checked(req, "npc"), Web.checked(req, "active"));
                Web.flash(req, "User saved.");
            }
            case "password" -> {
                String given = req.getParameter("password") == null ? "" : req.getParameter("password");
                String password = given.isEmpty() ? Tokens.readablePassword(10) : checkPassword(given);
                s.users.setPassword(sid, uid, PasswordHasher.hash(password));
                credentials(req, resp, List.of(card(uid, (String) u.get("username"), (String) u.get("displayName"), password, (Boolean) u.get("hasQr"))),
                        "New password for " + u.get("username"));
                return;
            }
            case "qr" -> {
                if (Web.p(req, "action").equals("disable")) {
                    s.users.setToken(sid, uid, null);
                    Web.flash(req, "QR login disabled for this user. Printed codes no longer work.");
                } else {
                    s.users.setToken(sid, uid, Tokens.random(24));
                    Web.flash(req, "New QR code created. The old printed code no longer works.");
                }
            }
            default -> throw new HttpError(404, "Not found");
        }
        Web.redirect(req, resp, "/users/" + sid + "/" + uid);
    }

    // ------------------------------------------------------------------ create

    private void create(HttpServletRequest req, HttpServletResponse resp, AdminServices s, long sid) throws ServletException, IOException {
        String username = Web.p(req, "username");
        String name = Web.p(req, "displayName");
        String about = Web.p(req, "about");
        String given = req.getParameter("password") == null ? "" : req.getParameter("password");
        checkUsername(username);
        checkName(name, about);
        if (s.users.usernames(sid).contains(username.toLowerCase())) {
            throw new IllegalArgumentException("Username '" + username + "' already exists in this session");
        }
        String password = given.isEmpty() ? Tokens.readablePassword(10) : checkPassword(given);
        long uid = s.users.create(sid, username, name, about, PasswordHasher.hash(password), Tokens.random(24), Web.checked(req, "npc"));
        credentials(req, resp, List.of(card(uid, username, name, password, true)), "User created");
    }

    /**
     * One user per line:  Display Name   |   username;Display Name   |   username;Display Name;password
     * (separator ; or TAB). A line with only a name gets a username derived from it (Anna de Vries -> anna.de.vries).
     */
    private void bulk(HttpServletRequest req, HttpServletResponse resp, AdminServices s, long sid) throws ServletException, IOException {
        String text = req.getParameter("lines") == null ? "" : req.getParameter("lines");
        boolean npc = Web.checked(req, "npc");
        Set<String> taken = s.users.usernames(sid);
        List<String[]> rows = new ArrayList<>();      // username, display name, password
        List<String> errors = new ArrayList<>();

        int n = 0;
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (++n > MAX_BULK_LINES) { errors.add("At most " + MAX_BULK_LINES + " users at a time."); break; }
            String[] f = line.split("[;\\t]", -1);
            for (int i = 0; i < f.length; i++) f[i] = f[i].trim();
            String username, name, password;
            if (f.length == 1) {
                name = f[0];
                username = Slug.username(name, taken);
                password = "";
            } else {
                username = f[0];
                name = f[1];
                password = f.length > 2 ? f[2] : "";
            }
            try {
                checkUsername(username);
                checkName(name, "");
                if (!password.isEmpty()) checkPassword(password);
                if (taken.contains(username.toLowerCase())) throw new IllegalArgumentException("username '" + username + "' is used twice or already exists");
            } catch (IllegalArgumentException e) {
                errors.add("Line " + n + " (" + line + "): " + e.getMessage());
                continue;
            }
            taken.add(username.toLowerCase());
            rows.add(new String[]{username, name, password.isEmpty() ? Tokens.readablePassword(10) : password});
        }
        if (rows.isEmpty() && errors.isEmpty()) errors.add("Nothing to create: the text box is empty.");
        if (!errors.isEmpty()) { resp.setStatus(400); showList(req, resp, sid, text, errors); return; }

        List<Map<String, Object>> cards = new ArrayList<>();
        for (String[] r : rows) {
            long uid = s.users.create(sid, r[0], r[1], "", PasswordHasher.hash(r[2]), Tokens.random(24), npc);
            cards.add(card(uid, r[0], r[1], r[2], true));
        }
        credentials(req, resp, cards, rows.size() + " users created");
    }

    // ------------------------------------------------------------------- views

    private void showList(HttpServletRequest req, HttpServletResponse resp, long sid, String bulkText, List<String> errors)
            throws ServletException, IOException {
        Web.session(req, sid);
        req.setAttribute("users", Web.svc(req).users.list(sid));
        req.setAttribute("bulkText", bulkText);
        req.setAttribute("errors", errors);
        Web.view(req, resp, "users");
    }

    private void credentials(HttpServletRequest req, HttpServletResponse resp, List<Map<String, Object>> cards, String title)
            throws ServletException, IOException {
        req.setAttribute("cards", cards);
        req.setAttribute("title", title);
        req.setAttribute("appName", Web.svc(req).appName);
        req.setAttribute("chatUrl", Web.svc(req).chatPublicUrl);
        Web.view(req, resp, "credentials");
    }

    private static Map<String, Object> card(long uid, String username, String displayName, String password, boolean hasQr) {
        return Rows.of("uid", uid, "username", username, "displayName", displayName, "password", password, "hasQr", hasQr);
    }

    // -------------------------------------------------------------- validation

    private static void checkUsername(String u) {
        if (!u.matches("[A-Za-z0-9._-]{2,50}")) throw new IllegalArgumentException("username: 2-50 characters (letters, digits, . _ -)");
    }

    private static void checkName(String name, String about) {
        if (name.isEmpty() || name.length() > 100) throw new IllegalArgumentException("display name: 1-100 characters");
        if (about.length() > 140) throw new IllegalArgumentException("about: at most 140 characters");
    }

    private static String checkPassword(String p) {
        if (p.length() < 6 || p.length() > 72) throw new IllegalArgumentException("password: 6-72 characters");
        return p;
    }
}
