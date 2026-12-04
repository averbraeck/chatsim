package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.repo.MessageRepo;
import org.chatsim.admin.repo.MessageRepo.Attachment;
import org.chatsim.admin.util.Rows;
import org.chatsim.admin.util.T;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 *  GET /messages/{sid}?conv=&user=&q=&from=&to=&page=      the message browser (newest first, 100 per page)
 *  GET /messages/{sid}/attachment/{id}                      an image sent in this session
 */
public class MessagesServlet extends AdminServlet {

    private static final int PAGE_SIZE = 100;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        String[] p = Web.segments(req);
        if (p.length == 3 && p[1].equals("attachment")) { attachment(resp, s, Web.id(p[0]), Web.id(p[2])); return; }
        if (p.length != 1) throw new HttpError(404, "Not found");

        long sid = Web.id(p[0]);
        Web.session(req, sid);
        Long conv = Web.optId(req.getParameter("conv"));
        Long user = Web.optId(req.getParameter("user"));
        String q = Web.p(req, "q");
        LocalDateTime from = T.parse(Web.p(req, "from"));
        LocalDateTime to = T.parse(Web.p(req, "to"));
        MessageRepo.Filter filter = new MessageRepo.Filter(conv, user, q, from, to);

        int total = s.messages.countMatching(sid, filter);
        int pages = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = 1;
        try {
            page = Math.max(1, Math.min(pages, Integer.parseInt(Web.p(req, "page").isEmpty() ? "1" : Web.p(req, "page"))));
        } catch (NumberFormatException ignored) {
            // keep page 1
        }

        List<Map<String, Object>> chatOptions = new ArrayList<>();
        s.chats.labels(sid).forEach((id, label) -> chatOptions.add(Rows.of("id", id, "label", label)));

        req.setAttribute("msgs", s.messages.search(sid, filter, true, (page - 1) * PAGE_SIZE, PAGE_SIZE));
        req.setAttribute("total", total);
        req.setAttribute("page", page);
        req.setAttribute("pages", pages);
        req.setAttribute("chatOptions", chatOptions);
        req.setAttribute("userOptions", s.users.list(sid));
        req.setAttribute("fConv", conv == null ? "" : conv.toString());
        req.setAttribute("fUser", user == null ? "" : user.toString());
        req.setAttribute("fQ", q);
        req.setAttribute("fFrom", Web.p(req, "from"));
        req.setAttribute("fTo", Web.p(req, "to"));
        // query string without "page", for the pager links
        req.setAttribute("baseQuery", "conv=" + (conv == null ? "" : conv) + "&user=" + (user == null ? "" : user)
                + "&q=" + java.net.URLEncoder.encode(q, java.nio.charset.StandardCharsets.UTF_8)
                + "&from=" + java.net.URLEncoder.encode(Web.p(req, "from"), java.nio.charset.StandardCharsets.UTF_8)
                + "&to=" + java.net.URLEncoder.encode(Web.p(req, "to"), java.nio.charset.StandardCharsets.UTF_8));
        Web.view(req, resp, "messages");
    }

    private void attachment(HttpServletResponse resp, AdminServices s, long sid, long attachmentId) throws IOException {
        Attachment a = s.messages.attachment(sid, attachmentId);
        if (a == null) throw new HttpError(404, "Unknown attachment");
        resp.setContentType(a.mime());
        resp.setContentLength(a.data().length);
        resp.setHeader("Cache-Control", "private, max-age=3600");
        resp.getOutputStream().write(a.data());
    }
}
