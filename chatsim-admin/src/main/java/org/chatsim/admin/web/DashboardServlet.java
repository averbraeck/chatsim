package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.common.security.Tokens;

import java.io.IOException;

/** The start page: all game sessions with their counts, and a form for a new one. */
public class DashboardServlet extends AdminServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        req.setAttribute("sessions", Web.svc(req).sessions.list());
        req.setAttribute("suggestCode", Tokens.readablePassword(5).toUpperCase());
        Web.view(req, resp, "dashboard");
    }
}
