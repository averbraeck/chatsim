package org.chatsim.common.web;

import com.google.gson.GsonBuilder;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.chatsim.common.jooq.Tables.GAME_SESSIONS;
import static org.chatsim.common.jooq.Tables.USERS;

/** Smoke test: GET /health returns JSON with DB status. Restrict or remove before the real game. */
public class HealthServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        ServletContext ctx = getServletContext();
        DSLContext dsl = BootstrapListener.dsl(ctx);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("app", ctx.getServletContextName());
        out.put("utc", Instant.now().toString());
        try {
            out.put("gameSessions", dsl.fetchCount(GAME_SESSIONS));
            out.put("users", dsl.fetchCount(USERS));
            out.put("db", "ok");
        } catch (DataAccessException e) {
            ctx.log("health: database check failed", e);
            out.put("db", "error");
            resp.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        }

        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        new GsonBuilder().serializeNulls().create().toJson(out, resp.getWriter());
    }
}
