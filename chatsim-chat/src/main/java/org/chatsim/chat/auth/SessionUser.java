package org.chatsim.chat.auth;

import java.io.Serializable;

/** What the HttpSession remembers about the logged-in player. Every query is scoped by sessionId. */
public record SessionUser(long userId, long sessionId, String sessionCode, String username, String displayName)
        implements Serializable {}
