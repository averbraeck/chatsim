package org.chatsim.chat.web;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.service.ChatServices;

import java.io.IOException;

/** POST /logout (CSRF token as form field "csrf"). */
public class LogoutServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        SessionUser u = Auth.user(req);
        if (u != null) {
            ChatServices.get(getServletContext()).audit.log(u.sessionId(), u.userId(), u.username(),
                    "logout", req.getRemoteAddr(), req.getHeader("User-Agent"));
        }
        Auth.logout(req);
        resp.sendRedirect(req.getContextPath() + "/login");
    }
}
