package org.chatsim.chat.web;

import com.google.gson.JsonObject;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.dto.Dto;
import org.chatsim.chat.service.ChatException;
import org.chatsim.chat.service.ChatServices;
import org.chatsim.chat.util.Http;
import org.chatsim.common.security.PasswordHasher;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON API under /api (login + CSRF header enforced by AuthFilter).
 *
 *  GET  /api/me                              own profile + csrf token
 *  GET  /api/contacts                        everyone else in my game session
 *  GET  /api/conversations                   chat list (last message, unread count)
 *  GET  /api/conversations/{id}              header: type, title, members
 *  GET  /api/conversations/{id}/messages     ?before=<messageId>&limit=50   oldest first
 *  POST /api/direct          {userId}        open (or create) the one-to-one chat with that user
 *  POST /api/settings/profile  {displayName, about}
 *  POST /api/settings/password {current, password}
 * Sending, reading and ticks go over the WebSocket; images via /upload/image.
 */
public class ApiServlet extends HttpServlet {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        handle(req, resp, false);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        handle(req, resp, true);
    }

    private void handle(HttpServletRequest req, HttpServletResponse resp, boolean post) throws IOException {
        try {
            SessionUser u = Auth.user(req);
            ChatServices s = ChatServices.get(getServletContext());
            String[] p = segments(req.getPathInfo());

            if (!post) {
                if (is(p, "me")) {
                    Dto.Contact me = s.users.profile(u.userId());
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("id", u.userId());
                    out.put("username", u.username());
                    out.put("displayName", me.displayName());
                    out.put("about", me.about());
                    out.put("avatarV", me.avatarV());
                    out.put("sessionCode", u.sessionCode());
                    out.put("csrf", Auth.csrf(req));
                    Http.json(resp, 200, out);
                    return;
                }
                if (is(p, "contacts")) {
                    Http.json(resp, 200, s.users.contacts(u.sessionId(), u.userId()));
                    return;
                }
                if (is(p, "conversations")) {
                    Http.json(resp, 200, s.conversations.listForUser(u.userId(), null));
                    return;
                }
                if (is(p, "conversations", "*")) {
                    long id = Http.id(p[1]);
                    requireMember(s, u, id);
                    Http.json(resp, 200, s.conversations.info(id));
                    return;
                }
                if (is(p, "conversations", "*", "messages")) {
                    long id = Http.id(p[1]);
                    requireMember(s, u, id);
                    Long before = req.getParameter("before") == null ? null : Http.id(req.getParameter("before"));
                    int limit = DEFAULT_LIMIT;
                    if (req.getParameter("limit") != null) limit = (int) Math.max(1, Math.min(MAX_LIMIT, Http.id(req.getParameter("limit"))));
                    Http.json(resp, 200, s.messages.history(id, u.userId(), before, limit));
                    return;
                }
            } else {
                if (is(p, "direct")) {
                    JsonObject body = Http.readJson(req);
                    Long other = Http.lng(body, "userId");
                    if (other == null || !s.users.canMessage(u.sessionId(), u.userId(), other)) {
                        throw new ChatException(403, "You cannot start a chat with this user");
                    }
                    long convId = s.conversations.ensureDirect(u.sessionId(), u.userId(), other);
                    List<Dto.Conversation> one = s.conversations.listForUser(u.userId(), convId);
                    Http.json(resp, 200, one.get(0));
                    return;
                }
                if (is(p, "settings", "profile")) {
                    JsonObject body = Http.readJson(req);
                    String name = Http.str(body, "displayName");
                    String about = Http.str(body, "about");
                    name = name == null ? "" : name.strip();
                    about = about == null ? "" : about.strip();
                    if (name.isEmpty() || name.length() > 100) throw new ChatException(400, "Name must be 1-100 characters");
                    if (about.length() > 140) throw new ChatException(400, "About must be at most 140 characters");
                    s.users.updateProfile(u.userId(), name, about);
                    Auth.update(req, new SessionUser(u.userId(), u.sessionId(), u.sessionCode(), u.username(), name));
                    Http.json(resp, 200, s.users.profile(u.userId()));
                    return;
                }
                if (is(p, "settings", "password")) {
                    JsonObject body = Http.readJson(req);
                    String current = Http.str(body, "current");
                    String next = Http.str(body, "password");
                    if (next == null || next.length() < 6 || next.length() > 72) {
                        throw new ChatException(400, "The new password must be 6-72 characters");
                    }
                    if (!PasswordHasher.verify(current, s.users.passwordHash(u.userId()))) {
                        throw new ChatException(403, "Current password is wrong");
                    }
                    s.users.updatePasswordHash(u.userId(), PasswordHasher.hash(next));
                    Http.json(resp, 200, Map.of("ok", true));
                    return;
                }
            }
            throw new ChatException(404, "Unknown endpoint");
        } catch (ChatException e) {
            Http.error(resp, e.status(), e.getMessage());
        }
    }

    private static void requireMember(ChatServices s, SessionUser u, long convId) {
        if (!s.conversations.isMember(convId, u.userId())) throw new ChatException(403, "Not a member of this conversation");
    }

    private static String[] segments(String pathInfo) {
        if (pathInfo == null || pathInfo.equals("/")) return new String[0];
        return pathInfo.substring(1).split("/");
    }

    /** Pattern match on path segments; "*" matches any single segment. */
    private static boolean is(String[] actual, String... pattern) {
        if (actual.length != pattern.length) return false;
        for (int i = 0; i < pattern.length; i++) {
            if (!pattern[i].equals("*") && !pattern[i].equals(actual[i])) return false;
        }
        return true;
    }
}
