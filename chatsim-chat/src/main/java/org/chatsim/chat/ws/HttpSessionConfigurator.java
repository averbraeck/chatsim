package org.chatsim.chat.ws;

import jakarta.servlet.http.HttpSession;
import jakarta.websocket.HandshakeResponse;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpointConfig;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.service.ChatServices;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Copies the logged-in player and the service graph from the HTTP session into the WebSocket session.
 * Without a valid login (or with a foreign Origin) nothing is copied and ChatEndpoint closes the socket.
 */
public class HttpSessionConfigurator extends ServerEndpointConfig.Configurator {

    static final String PROP_USER = "chatsim.user";
    static final String PROP_SERVICES = "chatsim.services";

    @Override
    public void modifyHandshake(ServerEndpointConfig sec, HandshakeRequest request, HandshakeResponse response) {
        HttpSession http = (HttpSession) request.getHttpSession();
        if (http == null) return;
        SessionUser user = (SessionUser) http.getAttribute(Auth.ATTR_USER);
        ChatServices services = ChatServices.get(http.getServletContext());
        if (user == null || services == null || !originAllowed(request, services)) return;
        sec.getUserProperties().put(PROP_USER, user);
        sec.getUserProperties().put(PROP_SERVICES, services);
    }

    /** Browsers always send Origin on WebSocket handshakes; it must match this site (cross-site hijacking guard). */
    private static boolean originAllowed(HandshakeRequest request, ChatServices services) {
        String origin = header(request, "Origin");
        if (origin == null) return true;                         // non-browser client
        try {
            String authority = URI.create(origin).getAuthority();
            if (authority == null) return false;
            String host = header(request, "Host");
            return authority.equalsIgnoreCase(host)
                    || (services.allowedOriginAuthority != null && authority.equalsIgnoreCase(services.allowedOriginAuthority));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String header(HandshakeRequest request, String name) {
        for (Map.Entry<String, List<String>> e : request.getHeaders().entrySet()) {
            if (e.getKey().equalsIgnoreCase(name) && !e.getValue().isEmpty()) return e.getValue().get(0);
        }
        return null;
    }
}
