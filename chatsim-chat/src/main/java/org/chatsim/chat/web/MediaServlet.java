package org.chatsim.chat.web;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.repo.MessageRepository.AttachmentBlob;
import org.chatsim.chat.repo.UserRepository.Avatar;
import org.chatsim.chat.service.ChatServices;

import java.io.IOException;

/**
 *   GET /media/attachment/{id}   only for members of the conversation the image was sent in
 *   GET /media/avatar/{userId}   only within the viewer's own game session (use ?v=avatarV for cache busting)
 */
public class MediaServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String[] p = req.getPathInfo() == null ? new String[0] : req.getPathInfo().substring(1).split("/");
        if (p.length != 2) {
            resp.sendError(404);
            return;
        }
        long id;
        try {
            id = Long.parseLong(p[1]);
        } catch (NumberFormatException e) {
            resp.sendError(400);
            return;
        }
        SessionUser u = Auth.user(req);
        ChatServices s = ChatServices.get(getServletContext());

        if (p[0].equals("attachment")) {
            AttachmentBlob a = s.messages.attachment(id, u.userId());
            if (a == null) {
                resp.sendError(404);
                return;
            }
            write(resp, a.mime(), a.data(), "private, max-age=31536000, immutable");   // an attachment never changes
        } else if (p[0].equals("avatar")) {
            Avatar a = s.users.avatar(u.sessionId(), id);
            if (a == null) {
                resp.sendError(404);
                return;
            }
            write(resp, a.mime(), a.data(), "private, max-age=300");
        } else {
            resp.sendError(404);
        }
    }

    private static void write(HttpServletResponse resp, String mime, byte[] data, String cacheControl) throws IOException {
        resp.setContentType(mime);
        resp.setContentLength(data.length);
        resp.setHeader("Cache-Control", cacheControl);
        resp.setHeader("Content-Disposition", "inline");
        resp.getOutputStream().write(data);
    }
}
