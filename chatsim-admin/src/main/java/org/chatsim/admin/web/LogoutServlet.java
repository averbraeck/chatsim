package org.chatsim.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.auth.AdminAuth;

import java.io.IOException;

public class LogoutServlet extends AdminServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        AdminAuth.logout(req);
        Web.redirect(req, resp, "/login");
    }
}
