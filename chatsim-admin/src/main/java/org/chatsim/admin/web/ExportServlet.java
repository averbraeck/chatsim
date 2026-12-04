package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.util.T;

import java.io.IOException;
import java.util.Map;

/**
 *  GET /export/{sid}                              download page
 *  GET /export/{sid}/{messages|receipts|users|logins}.csv[?excel=1]
 * Times are UTC with millisecond precision, game times are the session's in-game clock.
 */
public class ExportServlet extends AdminServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        String[] p = Web.segments(req);
        if (p.length == 1) {
            Web.session(req, Web.id(p[0]));
            Web.view(req, resp, "export");
            return;
        }
        if (p.length != 2 || !p[1].endsWith(".csv")) throw new HttpError(404, "Not found");

        long sid = Web.id(p[0]);
        Map<String, Object> gs = Web.session(req, sid);
        String code = (String) gs.get("code");
        boolean excel = Web.checked(req, "excel");
        String stamp = T.show(T.now()).replace(" ", "_").replace(":", "").replace("-", "");
        String file = "chatsim_" + code + "_" + p[1].substring(0, p[1].length() - 4) + "_" + stamp + ".csv";

        switch (p[1]) {
            case "messages.csv" -> Csv.respond(resp, file, excel,
                    new String[]{"message_id", "session_code", "utc_time", "game_time", "conversation_id", "conversation_type",
                            "conversation", "sender_username", "sender_display_name", "msg_type", "body", "is_scripted",
                            "attachment_mime", "attachment_bytes"},
                    sink -> s.messages.exportMessages(sid, code, sink));
            case "receipts.csv" -> Csv.respond(resp, file, excel,
                    new String[]{"message_id", "session_code", "conversation_id", "sender_username", "recipient_username",
                            "sent_utc", "delivered_utc", "read_utc", "sent_game_time", "delivered_game_time", "read_game_time",
                            "read_delay_seconds"},
                    sink -> s.messages.exportReceipts(sid, code, sink));
            case "users.csv" -> Csv.respond(resp, file, excel,
                    new String[]{"user_id", "session_code", "username", "display_name", "about", "is_npc", "is_active",
                            "created_utc", "last_login_utc"},
                    sink -> s.messages.exportUsers(sid, code, sink));
            case "logins.csv" -> Csv.respond(resp, file, excel,
                    new String[]{"event_id", "session_code", "utc_time", "event", "username", "username_tried", "ip", "user_agent"},
                    sink -> s.messages.exportLogins(sid, code, sink));
            default -> throw new HttpError(404, "Not found");
        }
    }
}
