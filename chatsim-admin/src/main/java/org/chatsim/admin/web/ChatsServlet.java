package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.util.T;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 *  GET  /chats/{sid}                       all conversations + create forms
 *  POST /chats/{sid}/group | direct
 *  GET  /chats/{sid}/{cid}                 members, messages, add-message form, CSV import
 *  POST /chats/{sid}/{cid}/members | message | import
 */
public class ChatsServlet extends AdminServlet {

    private static final int MAX_IMPORT_ROWS = 2000;
    private static final int MAX_BODY = 4000;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        String[] p = Web.segments(req);
        if (p.length == 1) {
            long sid = Web.id(p[0]);
            Web.session(req, sid);
            req.setAttribute("chats", s.chats.list(sid));
            req.setAttribute("users", s.users.list(sid));
            Web.view(req, resp, "chats");
        } else if (p.length == 2) {
            long sid = Web.id(p[0]);
            long cid = Web.id(p[1]);
            Web.session(req, sid);
            Map<String, Object> conv = s.chats.get(sid, cid);
            if (conv == null) throw new HttpError(404, "Unknown conversation");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> members = (List<Map<String, Object>>) conv.get("members");
            Set<Object> memberIds = new HashSet<>();
            for (Map<String, Object> m : members) memberIds.add(m.get("id"));
            List<Map<String, Object>> candidates = new ArrayList<>();
            for (Map<String, Object> u : s.users.list(sid)) if (!memberIds.contains(u.get("id"))) candidates.add(u);
            req.setAttribute("conv", conv);
            req.setAttribute("members", members);
            req.setAttribute("candidates", candidates);
            req.setAttribute("msgs", s.messages.recent(sid, cid, 100));
            req.setAttribute("nowUtc", T.input(T.now()));
            Web.view(req, resp, "chat");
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
        Map<String, Object> gs = Web.session(req, sid);

        if (p.length == 2 && p[1].equals("group")) {
            String title = Web.p(req, "title");
            if (title.isEmpty() || title.length() > 100) throw new IllegalArgumentException("Group name: 1-100 characters");
            long cid = s.chats.createGroup(sid, title, Web.ids(req, "members"));
            Web.flash(req, "Group created.");
            Web.redirect(req, resp, "/chats/" + sid + "/" + cid);
            return;
        }
        if (p.length == 2 && p[1].equals("direct")) {
            long cid = s.chats.ensureDirect(sid, Web.id(Web.p(req, "a")), Web.id(Web.p(req, "b")));
            Web.flash(req, "Chat ready.");
            Web.redirect(req, resp, "/chats/" + sid + "/" + cid);
            return;
        }
        if (p.length != 3) throw new HttpError(404, "Not found");

        long cid = Web.id(p[1]);
        Map<String, Object> conv = s.chats.get(sid, cid);
        if (conv == null) throw new HttpError(404, "Unknown conversation");

        switch (p[2]) {
            case "members" -> {
                List<Long> ids = Web.ids(req, "users");
                if (ids.isEmpty()) throw new IllegalArgumentException("Select at least one user");
                s.chats.addMembers(sid, cid, ids);
                Web.flash(req, ids.size() + " member(s) added.");
            }
            case "message" -> {
                String text = Web.p(req, "text");
                if (text.isEmpty() || text.length() > MAX_BODY) throw new IllegalArgumentException("Message: 1-" + MAX_BODY + " characters");
                LocalDateTime utc = T.parse(Web.p(req, "utc"));
                if (utc == null) utc = T.now();
                LocalDateTime game = T.parse(Web.p(req, "game"));
                if (game == null) game = SessionServlet.gameAt(gs, utc);
                boolean unread = Web.checked(req, "unread");
                s.chats.addScripted(cid, Web.id(Web.p(req, "sender")), text, utc, game, !unread);
                Web.flash(req, unread
                        ? "Message added as unread. Players who are online see it within a few seconds."
                        : "Message added to the history (already read).");
            }
            case "import" -> Web.flash(req, importCsv(req, s, gs, cid, conv));
            default -> throw new HttpError(404, "Not found");
        }
        Web.redirect(req, resp, "/chats/" + sid + "/" + cid);
    }

    /**
     * CSV: sender,text[,utc[,game]] with an optional header row. The sender is a username of a member.
     * Rows are inserted in file order (messages are ordered by insertion), so list them chronologically.
     * Everything is validated first; on any error nothing is inserted.
     */
    private String importCsv(HttpServletRequest req, AdminServices s, Map<String, Object> gs, long cid, Map<String, Object> conv)
            throws IOException {
        String csv = req.getParameter("csv") == null ? "" : req.getParameter("csv");
        if (csv.isBlank()) throw new IllegalArgumentException("Paste some CSV first");
        boolean readByOthers = !Web.checked(req, "unread");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> members = (List<Map<String, Object>>) conv.get("members");
        Map<String, Long> byName = new HashMap<>();
        for (Map<String, Object> m : members) byName.put(((String) m.get("username")).toLowerCase(), (Long) m.get("id"));

        record Row(long sender, String text, LocalDateTime utc, LocalDateTime game) {}
        List<Row> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        LocalDateTime base = T.now();

        CSVFormat format = CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(true).setTrim(true).build();
        try (CSVParser parser = CSVParser.parse(csv, format)) {
            int line = 0;
            for (CSVRecord r : parser) {
                line++;
                if (line == 1 && r.get(0).equalsIgnoreCase("sender")) continue;       // header row
                if (rows.size() >= MAX_IMPORT_ROWS) { errors.add("At most " + MAX_IMPORT_ROWS + " messages at a time"); break; }
                try {
                    if (r.size() < 2) throw new IllegalArgumentException("need at least sender and text");
                    Long sender = byName.get(r.get(0).toLowerCase());
                    if (sender == null) throw new IllegalArgumentException("'" + r.get(0) + "' is not a member of this conversation");
                    String text = r.get(1);
                    if (text.isEmpty() || text.length() > MAX_BODY) throw new IllegalArgumentException("text must be 1-" + MAX_BODY + " characters");
                    LocalDateTime utc = r.size() > 2 ? T.parse(r.get(2)) : null;
                    if (utc == null) utc = base.plusNanos(rows.size() * 1_000_000L);    // keeps file order, 1 ms apart
                    LocalDateTime game = r.size() > 3 ? T.parse(r.get(3)) : null;
                    if (game == null) game = SessionServlet.gameAt(gs, utc);
                    rows.add(new Row(sender, text, utc, game));
                } catch (IllegalArgumentException e) {
                    errors.add("row " + line + ": " + e.getMessage());
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Nothing imported. " + String.join("; ", errors.subList(0, Math.min(errors.size(), 5)))
                    + (errors.size() > 5 ? " (+" + (errors.size() - 5) + " more)" : ""));
        }
        if (rows.isEmpty()) throw new IllegalArgumentException("No messages found in the CSV");
        for (Row r : rows) s.chats.addScripted(cid, r.sender(), r.text(), r.utc(), r.game(), readByOthers);
        return rows.size() + " messages imported" + (readByOthers ? " as read history." : " as unread messages.");
    }
}
