package org.chatsim.chat.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.chat.service.ChatException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class Http {

    private static final int MAX_JSON_BYTES = 64 * 1024;

    private Http() {}

    public static void json(HttpServletResponse resp, int status, Object body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        Json.GSON.toJson(body, resp.getWriter());
    }

    public static void error(HttpServletResponse resp, int status, String message) throws IOException {
        json(resp, status, Map.of("error", message));
    }

    public static JsonObject readJson(HttpServletRequest req) throws IOException {
        byte[] raw = req.getInputStream().readNBytes(MAX_JSON_BYTES + 1);
        if (raw.length > MAX_JSON_BYTES) throw new ChatException(413, "Request too large");
        try {
            JsonElement el = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8));
            if (!el.isJsonObject()) throw new ChatException(400, "JSON object expected");
            return el.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new ChatException(400, "Malformed JSON");
        }
    }

    public static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return (e != null && e.isJsonPrimitive()) ? e.getAsString() : null;
    }

    public static Long lng(JsonObject o, String key) {
        JsonElement e = o.get(key);
        try {
            return (e != null && e.isJsonPrimitive()) ? e.getAsLong() : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static long id(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            throw new ChatException(400, "Bad id");
        }
    }
}
