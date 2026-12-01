package org.chatsim.chat.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.service.ChatServices;

import java.io.IOException;

/** The single-page chat shell at the context root. Stage 3 replaces the JSP with the real UI. */
public class AppServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionUser u = Auth.user(req);
        ChatServices.get(getServletContext()).decorate(req);
        req.setAttribute("userId", u.userId());
        req.setAttribute("username", u.username());
        req.setAttribute("displayName", u.displayName());
        req.setAttribute("sessionCode", u.sessionCode());
        req.setAttribute("csrf", Auth.csrf(req));
        resp.setHeader("Cache-Control", "no-store");
        req.getRequestDispatcher("/WEB-INF/jsp/chat.jsp").forward(req, resp);
    }
}
