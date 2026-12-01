package org.chatsim.chat.service;

import jakarta.websocket.CloseReason;
import jakarta.websocket.Session;

import java.io.IOException;
import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Who is connected right now: userId -> open WebSocket sessions (one per browser tab/device). */
public final class ChatHub {

    private final ConcurrentHashMap<Long, Set<Session>> sessions = new ConcurrentHashMap<>();

    public void add(long userId, Session session) {
        sessions.compute(userId, (k, set) -> {
            if (set == null) set = ConcurrentHashMap.newKeySet();
            set.add(session);
            return set;
        });
    }

    public void remove(long userId, Session session) {
        sessions.computeIfPresent(userId, (k, set) -> {
            set.remove(session);
            return set.isEmpty() ? null : set;
        });
    }

    public boolean isOnline(long userId) {
        Set<Session> set = sessions.get(userId);
        return set != null && !set.isEmpty();
    }

    public void sendToAll(Collection<Long> userIds, String json) {
        for (long id : userIds) sendTo(id, json);
    }

    public void sendTo(long userId, String json) {
        Set<Session> set = sessions.get(userId);
        if (set == null) return;
        for (Session s : set) send(s, json);
    }

    public static void send(Session s, String json) {
        if (!s.isOpen()) return;
        synchronized (s) {                      // a WebSocket session must not be written concurrently
            try {
                s.getBasicRemote().sendText(json);
            } catch (IOException | IllegalStateException e) {
                try {
                    s.close(new CloseReason(CloseReason.CloseCodes.UNEXPECTED_CONDITION, "send failed"));
                } catch (IOException ignored) {
                    // already gone
                }
            }
        }
    }
}
