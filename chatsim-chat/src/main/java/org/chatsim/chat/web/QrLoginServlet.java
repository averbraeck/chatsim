package org.chatsim.chat.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.repo.UserRepository.LoginRow;
import org.chatsim.chat.service.ChatServices;

import java.io.IOException;

/** GET /qr?t=TOKEN: logs the owner of the token in and lands them in their chat list. */
public class QrLoginServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ChatServices s = ChatServices.get(getServletContext());
        String ip = req.getRemoteAddr();
        String token = req.getParameter("t");

        if (s.throttle.blocked("ip:" + ip, 40)) {
            resp.sendError(429);
            return;
        }
        LoginRow row = (token == null || token.length() < 16 || token.length() > 64)
                ? null : s.users.findByQrToken(token);

        if (row == null || !row.mayLogin()) {
            s.throttle.fail("ip:" + ip);
            s.audit.log(row == null ? null : row.sessionId(), row == null ? null : row.userId(), "(qr)",
                    "login_failed", ip, req.getHeader("User-Agent"));
            s.decorate(req);
            req.setAttribute("code", "");
            req.setAttribute("username", "");
            req.setAttribute("error", "This QR code is not valid (any more). Ask the organisers for a new one.");
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            req.getRequestDispatcher("/WEB-INF/jsp/login.jsp").forward(req, resp);
            return;
        }
        LoginSupport.complete(req, resp, s, row, "login_qr");   // redirect drops the token from the URL
    }
}
