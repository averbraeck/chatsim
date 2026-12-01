package org.chatsim.chat.ws;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import jakarta.websocket.CloseReason;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.server.ServerEndpoint;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.service.ChatException;
import org.chatsim.chat.service.ChatHub;
import org.chatsim.chat.service.ChatServices;
import org.chatsim.chat.util.Http;
import org.chatsim.chat.util.Json;

import java.io.IOException;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * WebSocket at /ws. JSON text frames.
 *
 * client -> server   {"t":"send","conv":12,"cid":"<uuid>","body":"hello"}
 *                    {"t":"read","conv":12,"upTo":345}        (everything up to message 345 is on screen)
 *                    {"t":"ping"}
 * server -> client   {"t":"msg","m":{...Message}}             new message (also echoed to the sender)
 *                    {"t":"status","conv":12,"u":[{"id":5,"s":"read"}]}   tick changes of your own messages
 *                    {"t":"readsync","conv":12,"upTo":345}     you read this on another device
 *                    {"t":"error","cid":"...","m":"..."}  {"t":"pong"}
 */
@ServerEndpoint(value = "/ws", configurator = HttpSessionConfigurator.class)
public class ChatEndpoint {

    private static final Logger LOG = Logger.getLogger(ChatEndpoint.class.getName());

    @OnOpen
    public void onOpen(Session session, EndpointConfig config) throws IOException {
        SessionUser u = (SessionUser) session.getUserProperties().get(HttpSessionConfigurator.PROP_USER);
        ChatServices services = (ChatServices) session.getUserProperties().get(HttpSessionConfigurator.PROP_SERVICES);
        if (u == null || services == null) {
            session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Not logged in"));
            return;
        }
        session.setMaxIdleTimeout(120_000);            // the browser pings every 30 s
        session.setMaxTextMessageBufferSize(64 * 1024);
        services.hub.add(u.userId(), session);
        try {
            services.chat.onConnect(u);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "onConnect failed for user " + u.userId(), e);
        }
    }

    @OnMessage(maxMessageSize = 64 * 1024)
    public void onMessage(String text, Session session) {
        SessionUser u = (SessionUser) session.getUserProperties().get(HttpSessionConfigurator.PROP_USER);
        ChatServices services = (ChatServices) session.getUserProperties().get(HttpSessionConfigurator.PROP_SERVICES);
        if (u == null || services == null) return;

        String cid = null;
        try {
            JsonObject f = JsonParser.parseString(text).getAsJsonObject();
            String type = Http.str(f, "t");
            cid = Http.str(f, "cid");
            if (type == null) throw new ChatException(400, "Missing frame type");
            switch (type) {
                case "send" -> services.chat.sendText(u, requireLong(f, "conv"), cid, Http.str(f, "body"));
                case "read" -> services.chat.markRead(u, requireLong(f, "conv"), requireLong(f, "upTo"));
                case "ping" -> ChatHub.send(session, "{\"t\":\"pong\"}");
                default -> throw new ChatException(400, "Unknown frame type");
            }
        } catch (ChatException e) {
            error(session, cid, e.getMessage());
        } catch (JsonParseException | IllegalStateException | ClassCastException e) {
            error(session, cid, "Malformed frame");
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "WebSocket frame failed for user " + u.userId(), e);
            error(session, cid, "Server error");
        }
    }

    @OnClose
    public void onClose(Session session, CloseReason reason) {
        SessionUser u = (SessionUser) session.getUserProperties().get(HttpSessionConfigurator.PROP_USER);
        ChatServices services = (ChatServices) session.getUserProperties().get(HttpSessionConfigurator.PROP_SERVICES);
        if (u != null && services != null) services.hub.remove(u.userId(), session);
    }

    @OnError
    public void onError(Session session, Throwable t) {
        LOG.log(Level.FINE, "WebSocket error", t);
    }

    private static long requireLong(JsonObject f, String key) {
        Long v = Http.lng(f, key);
        if (v == null) throw new ChatException(400, "Missing field " + key);
        return v;
    }

    private static void error(Session session, String cid, String message) {
        Map<String, Object> frame = new java.util.LinkedHashMap<>();
        frame.put("t", "error");
        frame.put("cid", cid);
        frame.put("m", message);
        ChatHub.send(session, Json.GSON.toJson(frame));
    }
}
