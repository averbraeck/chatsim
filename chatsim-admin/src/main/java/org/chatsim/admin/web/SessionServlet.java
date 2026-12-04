package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.util.T;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;

/**
 *  GET  /session/{sid}                 overview, settings, status, clock
 *  POST /session/new                   create
 *  POST /session/{sid}/settings|status|clock
 */
public class SessionServlet extends AdminServlet {

    private static final Set<String> STATUSES = Set.of("preparing", "active", "closed");

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String[] p = Web.segments(req);
        if (p.length != 1) throw new HttpError(404, "Not found");
        Web.session(req, Web.id(p[0]));
        Web.view(req, resp, "session");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        String[] p = Web.segments(req);
        if (p.length == 1 && p[0].equals("new")) {
            String code = Web.p(req, "code");
            validate(req, code);
            if (s.sessions.codeTaken(code, 0)) throw new IllegalArgumentException("That session code is already in use");
            long sid = s.sessions.create(code, Web.p(req, "name"), Web.p(req, "description"));
            Web.flash(req, "Game session created. Add users next.");
            Web.redirect(req, resp, "/session/" + sid);
            return;
        }
        if (p.length != 2) throw new HttpError(404, "Not found");
        long sid = Web.id(p[0]);
        Web.session(req, sid);

        switch (p[1]) {
            case "settings" -> {
                String code = Web.p(req, "code");
                validate(req, code);
                if (s.sessions.codeTaken(code, sid)) throw new IllegalArgumentException("That session code is already in use");
                s.sessions.update(sid, code, Web.p(req, "name"), Web.p(req, "description"));
                Web.flash(req, "Settings saved.");
            }
            case "status" -> {
                String status = Web.p(req, "status");
                if (!STATUSES.contains(status)) throw new IllegalArgumentException("Unknown status");
                s.sessions.setStatus(sid, status);
                Web.flash(req, "Session is now " + status + (status.equals("active")
                        ? ": players can log in." : status.equals("closed") ? ": nobody can log in; the data stays." : "."));
            }
            case "clock" -> {
                saveClock(req, s, sid);
                Web.flash(req, "Clock saved. The chat app applies it within about 15 seconds.");
            }
            default -> throw new HttpError(404, "Not found");
        }
        Web.redirect(req, resp, "/session/" + sid);
    }

    private static void validate(HttpServletRequest req, String code) {
        if (!code.matches("[A-Za-z0-9_-]{2,20}")) throw new IllegalArgumentException("Session code: 2-20 characters (letters, digits, - _)");
        String name = Web.p(req, "name");
        if (name.isEmpty() || name.length() > 100) throw new IllegalArgumentException("Name: 1-100 characters");
        if (Web.p(req, "description").length() > 500) throw new IllegalArgumentException("Description: at most 500 characters");
    }

    private static void saveClock(HttpServletRequest req, AdminServices s, long sid) {
        String mode = Web.p(req, "mode");
        if (mode.equals("none")) {
            s.sessions.setClock(sid, "none", null, null, 1.0);
        } else if (mode.equals("scaled")) {
            LocalDateTime gameStart = T.parse(Web.p(req, "gameStart"));
            if (gameStart == null) throw new IllegalArgumentException("Give the game time at which the clock starts");
            LocalDateTime realStart = Web.checked(req, "startNow") ? T.now().truncatedTo(ChronoUnit.SECONDS) : T.parse(Web.p(req, "realStart"));
            if (realStart == null) throw new IllegalArgumentException("Give the real (UTC) moment the clock starts, or tick 'start now'");
            double speed;
            try {
                speed = Web.p(req, "speed").isEmpty() ? 1.0 : Double.parseDouble(Web.p(req, "speed"));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Speed must be a number");
            }
            if (!(speed > 0) || speed > 100000) throw new IllegalArgumentException("Speed must be between 0 and 100000");
            s.sessions.setClock(sid, "scaled", gameStart, realStart, speed);
        } else {
            throw new IllegalArgumentException("Unknown clock mode");
        }
        s.clocks.invalidate(sid);
    }

    /** Game time that belongs to a UTC moment for a session map as returned by SessionRepo.get (null without a scaled clock). */
    static LocalDateTime gameAt(Map<String, Object> gs, LocalDateTime utc) {
        if (!"scaled".equals(gs.get("clockMode"))) return null;
        LocalDateTime gameStart = T.parse((String) gs.get("gameStart"));
        LocalDateTime realStart = T.parse((String) gs.get("realStart"));
        double speed = (Double) gs.get("speed");
        long realNanos = java.time.Duration.between(realStart, utc).toNanos();
        return gameStart.plusNanos((long) (realNanos * speed));
    }
}
