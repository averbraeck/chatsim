package org.chatsim.admin.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;
import org.chatsim.admin.auth.AdminAuth;
import org.chatsim.admin.auth.AdminUser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Small helpers shared by the servlets. */
final class Web {

    private Web() {}

    static AdminServices svc(HttpServletRequest req) {
        return AdminServices.get(req.getServletContext());
    }

    /** One-shot message shown on the next page (post/redirect/get). */
    static void flash(HttpServletRequest req, String message) {
        req.getSession().setAttribute("flash", message);
    }

    static void redirect(HttpServletRequest req, HttpServletResponse resp, String path) throws IOException {
        resp.sendRedirect(req.getContextPath() + path);
    }

    static void view(HttpServletRequest req, HttpServletResponse resp, String jsp) throws ServletException, IOException {
        req.setAttribute("v", svc(req).assetVersion);
        req.setAttribute("csrf", AdminAuth.csrf(req));
        AdminUser u = AdminAuth.user(req);
        if (u != null) req.setAttribute("adminName", u.username());
        resp.setHeader("Cache-Control", "no-store");
        req.getRequestDispatcher("/WEB-INF/jsp/" + jsp + ".jsp").forward(req, resp);
    }

    /** Path segments after the servlet path: /users/12/5/update -> [12, 5, update]. */
    static String[] segments(HttpServletRequest req) {
        String p = req.getPathInfo();
        if (p == null || p.equals("/")) return new String[0];
        return p.substring(1).split("/");
    }

    static long id(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            throw new HttpError(404, "Not found");
        }
    }

    /** Trimmed request parameter, "" when absent. */
    static String p(HttpServletRequest req, String name) {
        String v = req.getParameter(name);
        return v == null ? "" : v.trim();
    }

    static Long optId(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Bad id '" + s + "'");
        }
    }

    static boolean checked(HttpServletRequest req, String name) {
        String v = req.getParameter(name);
        return v != null && (v.equals("on") || v.equals("1") || v.equals("true"));
    }

    static List<Long> ids(HttpServletRequest req, String name) {
        List<Long> out = new ArrayList<>();
        String[] values = req.getParameterValues(name);
        if (values != null) for (String v : values) if (!v.isBlank()) out.add(Long.parseLong(v.trim()));
        return out;
    }

    /** Loads the session, makes it available to the page as ${gs} (drives the sub-navigation), 404 if unknown. */
    static Map<String, Object> session(HttpServletRequest req, long sid) {
        Map<String, Object> gs = svc(req).sessions.get(sid);
        if (gs == null) throw new HttpError(404, "Unknown game session");
        req.setAttribute("gs", gs);
        return gs;
    }
}
