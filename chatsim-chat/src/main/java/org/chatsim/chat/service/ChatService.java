package org.chatsim.chat.service;

import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.dto.Dto;
import org.chatsim.chat.repo.ConversationRepository;
import org.chatsim.chat.repo.MessageRepository;
import org.chatsim.chat.repo.MessageRepository.Affected;
import org.chatsim.chat.util.Json;
import org.chatsim.common.db.Db;
import org.chatsim.common.time.GameClock;
import org.chatsim.common.time.GameClockRegistry;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The chat rules in one place: membership checks, timestamping (UTC + the session's game time),
 * persistence, live push over WebSockets and tick (receipt) bookkeeping.
 */
public final class ChatService {

    private static final int MAX_BODY = 4000;
    private static final int MAX_CAPTION = 1000;
    private static final Pattern UUID_SHAPE = Pattern.compile("[0-9a-fA-F-]{36}");

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final GameClockRegistry clocks;
    private final ChatHub hub;

    public ChatService(ConversationRepository conversations, MessageRepository messages,
                       GameClockRegistry clocks, ChatHub hub) {
        this.conversations = conversations;
        this.messages = messages;
        this.clocks = clocks;
        this.hub = hub;
    }

    // ------------------------------------------------------------------- send

    public Dto.Message sendText(SessionUser u, long convId, String cid, String body) {
        String text = body == null ? "" : body.strip();
        if (text.isEmpty()) throw new ChatException(400, "Empty message");
        if (text.length() > MAX_BODY) throw new ChatException(400, "Message too long");
        return send(u, convId, cid, "text", text, null);
    }

    public Dto.Message sendImage(SessionUser u, long convId, String cid, String caption, ImageData image) {
        String text = caption == null ? null : caption.strip();
        if (text != null && text.isEmpty()) text = null;
        if (text != null && text.length() > MAX_CAPTION) throw new ChatException(400, "Caption too long");
        return send(u, convId, cid, "image", text, image);
    }

    private Dto.Message send(SessionUser u, long convId, String cid, String type, String body, ImageData image) {
        requireMember(u, convId);
        String clientId = (cid != null && UUID_SHAPE.matcher(cid).matches()) ? cid : null;
        if (clientId != null) {
            Long existing = messages.findByClientId(u.userId(), clientId);
            if (existing != null) return messages.get(existing, u.userId());   // retry of an already stored message
        }

        GameClock clock = clocks.forSession(u.sessionId());
        LocalDateTime utc = Db.utc(clock.utcNow());
        LocalDateTime game = Db.utc(clock.gameNow());

        long id = messages.create(new MessageRepository.NewMessage(
                convId, u.userId(), clientId, type, body, utc, game, image));
        Dto.Message dto = messages.get(id, u.userId());

        broadcast(dto, convId, u.userId(), utc, game);
        return dto;
    }

    /** Pushes to every member (the sender's other tabs included); recipients who are online get "delivered". */
    private void broadcast(Dto.Message dto, long convId, long senderId, LocalDateTime utc, LocalDateTime game) {
        List<Long> members = conversations.memberIds(convId);
        hub.sendToAll(members, Json.GSON.toJson(Map.of("t", "msg", "m", dto)));

        boolean anyDelivered = false;
        for (long member : members) {
            if (member != senderId && hub.isOnline(member)
                    && messages.markDelivered(List.of(dto.id()), member, utc, game) > 0) {
                anyDelivered = true;
            }
        }
        if (anyDelivered) pushStatus(senderId, convId, List.of(dto.id()));
    }

    /** A scripted message was inserted by the admin app: show it live to everybody who is online in that chat. */
    public void pushScripted(long messageId) {
        if (!messages.hasUnreadReceipts(messageId)) return;      // quiet history: shown when a chat is (re)opened
        MessageRepository.Header hd = messages.header(messageId);
        if (hd == null) return;
        Dto.Message dto = messages.get(messageId, hd.senderId());
        if (dto == null) return;
        GameClock clock = clocks.forSession(hd.sessionId());
        broadcast(dto, hd.convId(), hd.senderId(), Db.utc(clock.utcNow()), Db.utc(clock.gameNow()));
    }

    // ----------------------------------------------------------------- receipts

    /** The player has the conversation open and has seen everything up to {@code upToMessageId}. */
    public void markRead(SessionUser u, long convId, long upToMessageId) {
        requireMember(u, convId);
        GameClock clock = clocks.forSession(u.sessionId());
        List<Affected> affected = messages.markRead(u.userId(), convId, upToMessageId,
                Db.utc(clock.utcNow()), Db.utc(clock.gameNow()));
        if (affected.isEmpty()) return;

        hub.sendTo(u.userId(), Json.GSON.toJson(Map.of("t", "readsync", "conv", convId, "upTo", upToMessageId)));
        Map<Long, List<Long>> bySender = new LinkedHashMap<>();
        for (Affected a : affected) bySender.computeIfAbsent(a.senderId(), k -> new ArrayList<>()).add(a.messageId());
        bySender.forEach((sender, ids) -> pushStatus(sender, convId, ids));
    }

    /** Called when a WebSocket opens: everything that was waiting for this user is now delivered. */
    public void onConnect(SessionUser u) {
        GameClock clock = clocks.forSession(u.sessionId());
        List<Affected> affected = messages.deliverPending(u.userId(), Db.utc(clock.utcNow()), Db.utc(clock.gameNow()));
        Map<Long, Map<Long, List<Long>>> bySenderAndConv = new LinkedHashMap<>();
        for (Affected a : affected) {
            bySenderAndConv.computeIfAbsent(a.senderId(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(a.convId(), k -> new ArrayList<>()).add(a.messageId());
        }
        bySenderAndConv.forEach((sender, perConv) ->
                perConv.forEach((conv, ids) -> pushStatus(sender, conv, ids)));
    }

    /** Tells the author of the given messages how their ticks look now. */
    private void pushStatus(long senderId, long convId, List<Long> messageIds) {
        Map<Long, String> st = messages.statuses(messageIds);
        List<Map<String, Object>> updates = new ArrayList<>();
        for (long id : messageIds) updates.add(Map.of("id", id, "s", st.getOrDefault(id, "sent")));
        hub.sendTo(senderId, Json.GSON.toJson(Map.of("t", "status", "conv", convId, "u", updates)));
    }

    private void requireMember(SessionUser u, long convId) {
        if (!conversations.isMember(convId, u.userId())) throw new ChatException(403, "Not a member of this conversation");
    }
}
