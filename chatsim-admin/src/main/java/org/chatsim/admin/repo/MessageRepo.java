package org.chatsim.admin.repo;

import org.chatsim.admin.util.Rows;
import org.chatsim.admin.util.T;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.chatsim.common.jooq.Tables.ATTACHMENTS;
import static org.chatsim.common.jooq.Tables.CONVERSATIONS;
import static org.chatsim.common.jooq.Tables.GAME_SESSIONS;
import static org.chatsim.common.jooq.Tables.LOGIN_EVENTS;
import static org.chatsim.common.jooq.Tables.MESSAGES;
import static org.chatsim.common.jooq.Tables.MESSAGE_RECEIPTS;
import static org.chatsim.common.jooq.Tables.USERS;
import static org.jooq.impl.DSL.count;

/** Read side of the admin app: message browser and the CSV exports for analysis. */
public final class MessageRepo {

    /** All fields optional. from/to are UTC and refer to messages.created_at. */
    public record Filter(Long convId, Long senderId, String q, LocalDateTime from, LocalDateTime to) {}

    public record Attachment(String mime, String fileName, byte[] data) {}

    /** Receives export rows one by one (so big exports are streamed, never held in memory). */
    public interface RowSink {
        void row(Object... cells) throws IOException;
    }

    private final DSLContext dsl;
    private final ChatRepo chats;

    public MessageRepo(DSLContext dsl, ChatRepo chats) {
        this.dsl = dsl;
        this.chats = chats;
    }

    private Condition cond(long sid, Filter f) {
        Condition c = CONVERSATIONS.GAME_SESSION_ID.eq(sid);
        if (f.convId() != null) c = c.and(MESSAGES.CONVERSATION_ID.eq(f.convId()));
        if (f.senderId() != null) c = c.and(MESSAGES.SENDER_ID.eq(f.senderId()));
        if (f.q() != null && !f.q().isBlank()) c = c.and(MESSAGES.BODY.containsIgnoreCase(f.q().trim()));
        if (f.from() != null) c = c.and(MESSAGES.CREATED_AT.ge(f.from()));
        if (f.to() != null) c = c.and(MESSAGES.CREATED_AT.le(f.to()));
        return c;
    }

    public int countMatching(long sid, Filter f) {
        return dsl.fetchCount(dsl.selectOne().from(MESSAGES)
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .where(cond(sid, f)));
    }

    /** One page of messages; newestFirst = false gives chronological order. Rows are maps for the JSPs. */
    public List<Map<String, Object>> search(long sid, Filter f, boolean newestFirst, int offset, int limit) {
        Map<Long, String> labels = chats.labels(sid);
        var rows = dsl.select(MESSAGES.ID, MESSAGES.CREATED_AT, MESSAGES.GAME_TIME, MESSAGES.CONVERSATION_ID,
                        USERS.USERNAME, USERS.DISPLAY_NAME, MESSAGES.MSG_TYPE, MESSAGES.BODY, MESSAGES.IS_SCRIPTED,
                        ATTACHMENTS.ID, ATTACHMENTS.MIME_TYPE)
                .from(MESSAGES)
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .join(USERS).on(USERS.ID.eq(MESSAGES.SENDER_ID))
                .leftJoin(ATTACHMENTS).on(ATTACHMENTS.MESSAGE_ID.eq(MESSAGES.ID))
                .where(cond(sid, f))
                .orderBy(newestFirst ? MESSAGES.ID.desc() : MESSAGES.ID.asc())
                .limit(limit).offset(offset)
                .fetch();

        List<Long> ids = rows.getValues(MESSAGES.ID);
        Map<Long, String> receipts = receiptSummary(ids);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Record r : rows) {
            long id = r.get(MESSAGES.ID);
            out.add(Rows.of("id", id, "utc", T.showMs(r.get(MESSAGES.CREATED_AT)), "game", T.showMs(r.get(MESSAGES.GAME_TIME)),
                    "convId", r.get(MESSAGES.CONVERSATION_ID), "conv", labels.getOrDefault(r.get(MESSAGES.CONVERSATION_ID), "?"),
                    "sender", r.get(USERS.USERNAME), "senderName", r.get(USERS.DISPLAY_NAME),
                    "type", r.get(MESSAGES.MSG_TYPE), "body", r.get(MESSAGES.BODY),
                    "scripted", Rows.bool(r.get(MESSAGES.IS_SCRIPTED)),
                    "attId", r.get(ATTACHMENTS.ID), "attMime", r.get(ATTACHMENTS.MIME_TYPE),
                    "receipts", receipts.getOrDefault(id, "")));
        }
        return out;
    }

    /** "read/delivered/total" per message, e.g. "2/3/3" = two of three recipients read it. */
    private Map<Long, String> receiptSummary(Collection<Long> messageIds) {
        Map<Long, String> out = new HashMap<>();
        if (messageIds.isEmpty()) return out;
        Field<Integer> total = count().as("total");
        Field<Integer> delivered = count(MESSAGE_RECEIPTS.DELIVERED_AT).as("delivered");
        Field<Integer> read = count(MESSAGE_RECEIPTS.READ_AT).as("read_cnt");
        for (Record r : dsl.select(MESSAGE_RECEIPTS.MESSAGE_ID, total, delivered, read).from(MESSAGE_RECEIPTS)
                .where(MESSAGE_RECEIPTS.MESSAGE_ID.in(messageIds)).groupBy(MESSAGE_RECEIPTS.MESSAGE_ID).fetch()) {
            out.put(r.get(MESSAGE_RECEIPTS.MESSAGE_ID), r.get(read) + "/" + r.get(delivered) + "/" + r.get(total));
        }
        return out;
    }

    /** The newest {@code limit} messages of one conversation in chronological order (conversation detail page). */
    public List<Map<String, Object>> recent(long sid, long cid, int limit) {
        List<Map<String, Object>> rows = new ArrayList<>(search(sid, new Filter(cid, null, null, null, null), true, 0, limit));
        Collections.reverse(rows);
        return rows;
    }

    public Attachment attachment(long sid, long attachmentId) {
        Record r = dsl.select(ATTACHMENTS.MIME_TYPE, ATTACHMENTS.FILE_NAME, ATTACHMENTS.DATA).from(ATTACHMENTS)
                .join(MESSAGES).on(MESSAGES.ID.eq(ATTACHMENTS.MESSAGE_ID))
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .where(ATTACHMENTS.ID.eq(attachmentId)).and(CONVERSATIONS.GAME_SESSION_ID.eq(sid)).fetchOne();
        return r == null ? null
                : new Attachment(r.get(ATTACHMENTS.MIME_TYPE), r.get(ATTACHMENTS.FILE_NAME), r.get(ATTACHMENTS.DATA));
    }

    // ------------------------------------------------------------------ exports

    public void exportMessages(long sid, String sessionCode, RowSink sink) throws IOException {
        Map<Long, String> labels = chats.labels(sid);
        try (var cursor = dsl.select(MESSAGES.ID, MESSAGES.CREATED_AT, MESSAGES.GAME_TIME, MESSAGES.CONVERSATION_ID,
                        CONVERSATIONS.TYPE, CONVERSATIONS.TITLE, USERS.USERNAME, USERS.DISPLAY_NAME, MESSAGES.MSG_TYPE,
                        MESSAGES.BODY, MESSAGES.IS_SCRIPTED, ATTACHMENTS.MIME_TYPE, ATTACHMENTS.SIZE_BYTES)
                .from(MESSAGES)
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .join(USERS).on(USERS.ID.eq(MESSAGES.SENDER_ID))
                .leftJoin(ATTACHMENTS).on(ATTACHMENTS.MESSAGE_ID.eq(MESSAGES.ID))
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(sid))
                .orderBy(MESSAGES.ID)
                .fetchLazy()) {
            while (cursor.hasNext()) {
                Record r = cursor.fetchNext();
                sink.row(r.get(MESSAGES.ID), sessionCode, T.showMs(r.get(MESSAGES.CREATED_AT)), T.showMs(r.get(MESSAGES.GAME_TIME)),
                        r.get(MESSAGES.CONVERSATION_ID), r.get(CONVERSATIONS.TYPE), labels.get(r.get(MESSAGES.CONVERSATION_ID)),
                        r.get(USERS.USERNAME), r.get(USERS.DISPLAY_NAME), r.get(MESSAGES.MSG_TYPE), r.get(MESSAGES.BODY),
                        Rows.bool(r.get(MESSAGES.IS_SCRIPTED)), r.get(ATTACHMENTS.MIME_TYPE), r.get(ATTACHMENTS.SIZE_BYTES));
            }
        }
    }

    public void exportReceipts(long sid, String sessionCode, RowSink sink) throws IOException {
        var sender = USERS.as("sender");
        var recipient = USERS.as("recipient");
        try (var cursor = dsl.select(MESSAGE_RECEIPTS.MESSAGE_ID, MESSAGES.CONVERSATION_ID, sender.USERNAME, recipient.USERNAME,
                        MESSAGES.CREATED_AT, MESSAGE_RECEIPTS.DELIVERED_AT, MESSAGE_RECEIPTS.READ_AT,
                        MESSAGES.GAME_TIME, MESSAGE_RECEIPTS.DELIVERED_GAME_TIME, MESSAGE_RECEIPTS.READ_GAME_TIME)
                .from(MESSAGE_RECEIPTS)
                .join(MESSAGES).on(MESSAGES.ID.eq(MESSAGE_RECEIPTS.MESSAGE_ID))
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .join(sender).on(sender.ID.eq(MESSAGES.SENDER_ID))
                .join(recipient).on(recipient.ID.eq(MESSAGE_RECEIPTS.USER_ID))
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(sid))
                .orderBy(MESSAGE_RECEIPTS.MESSAGE_ID, recipient.USERNAME)
                .fetchLazy()) {
            while (cursor.hasNext()) {
                Record r = cursor.fetchNext();
                LocalDateTime sent = r.get(MESSAGES.CREATED_AT);
                LocalDateTime read = r.get(MESSAGE_RECEIPTS.READ_AT);
                sink.row(r.get(MESSAGE_RECEIPTS.MESSAGE_ID), sessionCode, r.get(MESSAGES.CONVERSATION_ID),
                        r.get(sender.USERNAME), r.get(recipient.USERNAME),
                        T.showMs(sent), T.showMs(r.get(MESSAGE_RECEIPTS.DELIVERED_AT)), T.showMs(read),
                        T.showMs(r.get(MESSAGES.GAME_TIME)), T.showMs(r.get(MESSAGE_RECEIPTS.DELIVERED_GAME_TIME)),
                        T.showMs(r.get(MESSAGE_RECEIPTS.READ_GAME_TIME)),
                        read == null ? null : Duration.between(sent, read).toMillis() / 1000.0);
            }
        }
    }

    public void exportUsers(long sid, String sessionCode, RowSink sink) throws IOException {
        for (Record r : dsl.select(USERS.ID, USERS.USERNAME, USERS.DISPLAY_NAME, USERS.ABOUT, USERS.IS_NPC, USERS.IS_ACTIVE,
                        USERS.CREATED_AT, USERS.LAST_LOGIN_AT)
                .from(USERS).where(USERS.GAME_SESSION_ID.eq(sid)).orderBy(USERS.ID).fetch()) {
            sink.row(r.get(USERS.ID), sessionCode, r.get(USERS.USERNAME), r.get(USERS.DISPLAY_NAME), r.get(USERS.ABOUT),
                    Rows.bool(r.get(USERS.IS_NPC)), Rows.bool(r.get(USERS.IS_ACTIVE)),
                    T.show(r.get(USERS.CREATED_AT)), T.show(r.get(USERS.LAST_LOGIN_AT)));
        }
    }

    public void exportLogins(long sid, String sessionCode, RowSink sink) throws IOException {
        for (Record r : dsl.select(LOGIN_EVENTS.ID, LOGIN_EVENTS.CREATED_AT, LOGIN_EVENTS.EVENT, USERS.USERNAME,
                        LOGIN_EVENTS.USERNAME_TRIED, LOGIN_EVENTS.IP, LOGIN_EVENTS.USER_AGENT)
                .from(LOGIN_EVENTS).leftJoin(USERS).on(USERS.ID.eq(LOGIN_EVENTS.USER_ID))
                .where(LOGIN_EVENTS.GAME_SESSION_ID.eq(sid)).orderBy(LOGIN_EVENTS.ID).fetch()) {
            sink.row(r.get(LOGIN_EVENTS.ID), sessionCode, T.showMs(r.get(LOGIN_EVENTS.CREATED_AT)), r.get(LOGIN_EVENTS.EVENT),
                    r.get(USERS.USERNAME), r.get(LOGIN_EVENTS.USERNAME_TRIED), r.get(LOGIN_EVENTS.IP), r.get(LOGIN_EVENTS.USER_AGENT));
        }
    }
}
