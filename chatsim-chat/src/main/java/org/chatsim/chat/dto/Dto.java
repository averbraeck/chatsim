package org.chatsim.chat.dto;

import java.util.List;

/** JSON shapes of the REST API and WebSocket frames (Gson serialises records by component name). */
public final class Dto {

    private Dto() {}

    public record Attachment(long id, String mime, Integer w, Integer h) {}

    /**
     * status is only set on the viewer's own messages: "sent" | "delivered" | "read"
     * (in groups: delivered/read once ALL other members have it). Times are UTC ISO strings.
     */
    public record Message(long id, long conv, long senderId, String senderName, String type, String body,
                          String createdAt, String gameTime, String cid, boolean scripted,
                          Attachment att, String status) {}

    /** avatarV = avatar version (epoch millis) or null when the user has no avatar. */
    public record Contact(long id, String displayName, String about, Long avatarV) {}

    public record Member(long id, String displayName, String about, Long avatarV) {}

    /** For direct chats title/partnerId/about/avatarV describe the other person. */
    public record Conversation(long id, String type, String title, Long partnerId, Long avatarV, String about,
                               Long lastSenderId, String lastSenderName, String lastType, String lastBody,
                               String lastAt, String lastGameAt, int unread) {}

    public record ConversationInfo(long id, String type, String title, List<Member> members) {}
}
