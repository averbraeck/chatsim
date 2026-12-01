package org.chatsim.chat.repo;

import org.chatsim.chat.dto.Dto;
import org.chatsim.chat.service.ImageData;
import org.chatsim.chat.util.Fmt;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.chatsim.common.jooq.Tables.ATTACHMENTS;
import static org.chatsim.common.jooq.Tables.CONVERSATIONS;
import static org.chatsim.common.jooq.Tables.CONVERSATION_MEMBERS;
import static org.chatsim.common.jooq.Tables.MESSAGES;
import static org.chatsim.common.jooq.Tables.MESSAGE_RECEIPTS;
import static org.chatsim.common.jooq.Tables.USERS;
import static org.jooq.impl.DSL.coalesce;
import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.val;

public final class MessageRepository {

    public record NewMessage(long convId, long senderId, String cid, String type, String body,
                             LocalDateTime utc, LocalDateTime game, ImageData image) {}

    /** A receipt row that just changed state. */
    public record Affected(long messageId, long senderId, long convId) {}

    public record AttachmentBlob(String mime, String fileName, byte[] data) {}

    /** Where a message belongs; used when the admin app injects messages behind our back. */
    public record Header(long convId, long senderId, long sessionId) {}

    public record Scan(long cursor, List<Long> scriptedIds) {}

    private static final int CHUNK = 500;

    private final DSLContext dsl;

    public MessageRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    // ------------------------------------------------------------------ write

    /** Inserts message (+ image) and one receipt per other member, in one transaction. Returns the id. */
    public long create(NewMessage m) {
        return dsl.transactionResult(cfg -> {
            DSLContext tx = DSL.using(cfg);
            long id = tx.insertInto(MESSAGES)
                    .set(MESSAGES.CONVERSATION_ID, m.convId())
                    .set(MESSAGES.SENDER_ID, m.senderId())
                    .set(MESSAGES.CLIENT_MSG_ID, m.cid())
                    .set(MESSAGES.MSG_TYPE, m.type())
                    .set(MESSAGES.BODY, m.body())
                    .set(MESSAGES.CREATED_AT, m.utc())
                    .set(MESSAGES.GAME_TIME, m.game())
                    .returning(MESSAGES.ID).fetchOne().get(MESSAGES.ID);

            if (m.image() != null) {
                ImageData img = m.image();
                tx.insertInto(ATTACHMENTS)
                        .set(ATTACHMENTS.MESSAGE_ID, id)
                        .set(ATTACHMENTS.MIME_TYPE, img.mime())
                        .set(ATTACHMENTS.FILE_NAME, img.fileName())
                        .set(ATTACHMENTS.SIZE_BYTES, img.data().length)
                        .set(ATTACHMENTS.WIDTH, toShort(img.width()))
                        .set(ATTACHMENTS.HEIGHT, toShort(img.height()))
                        .set(ATTACHMENTS.DATA, img.data())
                        .execute();
            }

            // one receipt per recipient, in a single INSERT ... SELECT
            tx.insertInto(MESSAGE_RECEIPTS, MESSAGE_RECEIPTS.MESSAGE_ID, MESSAGE_RECEIPTS.USER_ID)
                    .select(select(val(id), CONVERSATION_MEMBERS.USER_ID)
                            .from(CONVERSATION_MEMBERS)
                            .where(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(m.convId()))
                            .and(CONVERSATION_MEMBERS.USER_ID.ne(m.senderId())))
                    .execute();
            return id;
        });
    }

    private static Short toShort(Integer v) {
        return (v == null || v < 1 || v > Short.MAX_VALUE) ? null : v.shortValue();
    }

    /** Idempotency for retries: has this sender already stored a message with this client id? */
    public Long findByClientId(long senderId, String cid) {
        return dsl.select(MESSAGES.ID).from(MESSAGES)
                .where(MESSAGES.SENDER_ID.eq(senderId)).and(MESSAGES.CLIENT_MSG_ID.eq(cid))
                .fetchOne(MESSAGES.ID);
    }

    // ------------------------------------------------------------------- read

    public Dto.Message get(long messageId, long viewerId) {
        List<Dto.Message> l = fetch(MESSAGES.ID.eq(messageId), 1, viewerId);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Up to {@code limit} messages older than beforeId (or the newest ones), oldest first. */
    public List<Dto.Message> history(long convId, long viewerId, Long beforeId, int limit) {
        Condition cond = MESSAGES.CONVERSATION_ID.eq(convId);
        if (beforeId != null) cond = cond.and(MESSAGES.ID.lt(beforeId));
        return fetch(cond, limit, viewerId);
    }

    private List<Dto.Message> fetch(Condition cond, int limit, long viewerId) {
        var rows = dsl.select(MESSAGES.ID, MESSAGES.CONVERSATION_ID, MESSAGES.SENDER_ID, USERS.DISPLAY_NAME,
                        MESSAGES.MSG_TYPE, MESSAGES.BODY, MESSAGES.CREATED_AT, MESSAGES.GAME_TIME,
                        MESSAGES.CLIENT_MSG_ID, MESSAGES.IS_SCRIPTED,
                        ATTACHMENTS.ID, ATTACHMENTS.MIME_TYPE, ATTACHMENTS.WIDTH, ATTACHMENTS.HEIGHT)
                .from(MESSAGES)
                .join(USERS).on(USERS.ID.eq(MESSAGES.SENDER_ID))
                .leftJoin(ATTACHMENTS).on(ATTACHMENTS.MESSAGE_ID.eq(MESSAGES.ID))   // metadata only, never the BLOB
                .where(cond)
                .orderBy(MESSAGES.ID.desc())
                .limit(limit)
                .fetch();

        Set<Long> mine = new HashSet<>();
        for (Record r : rows) if (r.get(MESSAGES.SENDER_ID) == viewerId) mine.add(r.get(MESSAGES.ID));
        Map<Long, String> status = mine.isEmpty() ? Map.of() : statuses(mine);

        List<Dto.Message> out = new ArrayList<>(rows.size());
        for (Record r : rows) {
            long id = r.get(MESSAGES.ID);
            long sender = r.get(MESSAGES.SENDER_ID);
            Dto.Attachment att = r.get(ATTACHMENTS.ID) == null ? null
                    : new Dto.Attachment(r.get(ATTACHMENTS.ID), r.get(ATTACHMENTS.MIME_TYPE),
                            Fmt.intOrNull(r.get(ATTACHMENTS.WIDTH)), Fmt.intOrNull(r.get(ATTACHMENTS.HEIGHT)));
            out.add(new Dto.Message(id, r.get(MESSAGES.CONVERSATION_ID), sender, r.get(USERS.DISPLAY_NAME),
                    r.get(MESSAGES.MSG_TYPE), r.get(MESSAGES.BODY),
                    Fmt.iso(r.get(MESSAGES.CREATED_AT)), Fmt.iso(r.get(MESSAGES.GAME_TIME)),
                    r.get(MESSAGES.CLIENT_MSG_ID), Fmt.bool(r.get(MESSAGES.IS_SCRIPTED)), att,
                    sender == viewerId ? status.getOrDefault(id, "sent") : null));
        }
        Collections.reverse(out);   // newest-first query -> oldest-first result
        return out;
    }

    /**
     * Aggregated tick state per message: "read" when every recipient read it, "delivered" when every
     * recipient has it, otherwise "sent". Messages without any receipt are "sent".
     */
    public Map<Long, String> statuses(Collection<Long> messageIds) {
        Map<Long, String> out = new HashMap<>();
        if (messageIds.isEmpty()) return out;
        Field<Integer> total = count().as("total");
        Field<Integer> delivered = count(MESSAGE_RECEIPTS.DELIVERED_AT).as("delivered");
        Field<Integer> read = count(MESSAGE_RECEIPTS.READ_AT).as("read_cnt");
        for (Record r : dsl.select(MESSAGE_RECEIPTS.MESSAGE_ID, total, delivered, read)
                .from(MESSAGE_RECEIPTS)
                .where(MESSAGE_RECEIPTS.MESSAGE_ID.in(messageIds))
                .groupBy(MESSAGE_RECEIPTS.MESSAGE_ID)
                .fetch()) {
            int t = r.get(total);
            String s = "sent";
            if (t > 0 && r.get(read) == t) s = "read";
            else if (t > 0 && r.get(delivered) == t) s = "delivered";
            out.put(r.get(MESSAGE_RECEIPTS.MESSAGE_ID), s);
        }
        return out;
    }

    // ---------------------------------------------------------------- receipts

    /** Marks the given messages as delivered to one recipient. Returns how many rows changed. */
    public int markDelivered(Collection<Long> messageIds, long userId, LocalDateTime utc, LocalDateTime game) {
        return dsl.update(MESSAGE_RECEIPTS)
                .set(MESSAGE_RECEIPTS.DELIVERED_AT, utc)
                .set(MESSAGE_RECEIPTS.DELIVERED_GAME_TIME, game)
                .where(MESSAGE_RECEIPTS.USER_ID.eq(userId))
                .and(MESSAGE_RECEIPTS.MESSAGE_ID.in(messageIds))
                .and(MESSAGE_RECEIPTS.DELIVERED_AT.isNull())
                .execute();
    }

    /** The user just connected: everything addressed to them that is still undelivered is now delivered. */
    public List<Affected> deliverPending(long userId, LocalDateTime utc, LocalDateTime game) {
        List<Affected> pending = dsl.select(MESSAGE_RECEIPTS.MESSAGE_ID, MESSAGES.SENDER_ID, MESSAGES.CONVERSATION_ID)
                .from(MESSAGE_RECEIPTS)
                .join(MESSAGES).on(MESSAGES.ID.eq(MESSAGE_RECEIPTS.MESSAGE_ID))
                .where(MESSAGE_RECEIPTS.USER_ID.eq(userId))
                .and(MESSAGE_RECEIPTS.DELIVERED_AT.isNull())
                .fetch(r -> new Affected(r.get(MESSAGE_RECEIPTS.MESSAGE_ID), r.get(MESSAGES.SENDER_ID),
                        r.get(MESSAGES.CONVERSATION_ID)));
        List<Long> ids = pending.stream().map(Affected::messageId).toList();
        for (int i = 0; i < ids.size(); i += CHUNK) {
            markDelivered(ids.subList(i, Math.min(ids.size(), i + CHUNK)), userId, utc, game);
        }
        return pending;
    }

    /** The reader has seen every message of the conversation up to {@code upTo}. */
    public List<Affected> markRead(long userId, long convId, long upTo, LocalDateTime utc, LocalDateTime game) {
        List<Affected> unread = dsl.select(MESSAGE_RECEIPTS.MESSAGE_ID, MESSAGES.SENDER_ID)
                .from(MESSAGE_RECEIPTS)
                .join(MESSAGES).on(MESSAGES.ID.eq(MESSAGE_RECEIPTS.MESSAGE_ID))
                .where(MESSAGE_RECEIPTS.USER_ID.eq(userId))
                .and(MESSAGES.CONVERSATION_ID.eq(convId))
                .and(MESSAGES.ID.le(upTo))
                .and(MESSAGE_RECEIPTS.READ_AT.isNull())
                .fetch(r -> new Affected(r.get(MESSAGE_RECEIPTS.MESSAGE_ID), r.get(MESSAGES.SENDER_ID), convId));
        List<Long> ids = unread.stream().map(Affected::messageId).toList();
        for (int i = 0; i < ids.size(); i += CHUNK) {
            dsl.update(MESSAGE_RECEIPTS)
                    .set(MESSAGE_RECEIPTS.READ_AT, utc)
                    .set(MESSAGE_RECEIPTS.READ_GAME_TIME, game)
                    .set(MESSAGE_RECEIPTS.DELIVERED_AT, coalesce(MESSAGE_RECEIPTS.DELIVERED_AT, utc))
                    .set(MESSAGE_RECEIPTS.DELIVERED_GAME_TIME, coalesce(MESSAGE_RECEIPTS.DELIVERED_GAME_TIME, game))
                    .where(MESSAGE_RECEIPTS.USER_ID.eq(userId))
                    .and(MESSAGE_RECEIPTS.MESSAGE_ID.in(ids.subList(i, Math.min(ids.size(), i + CHUNK))))
                    .and(MESSAGE_RECEIPTS.READ_AT.isNull())
                    .execute();
        }
        return unread;
    }

    // ------------------------------------------- messages inserted by the admin app
    public Header header(long messageId) {
        Record r = dsl.select(MESSAGES.CONVERSATION_ID, MESSAGES.SENDER_ID, CONVERSATIONS.GAME_SESSION_ID)
                .from(MESSAGES)
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .where(MESSAGES.ID.eq(messageId))
                .fetchOne();
        return r == null ? null : new Header(r.get(MESSAGES.CONVERSATION_ID), r.get(MESSAGES.SENDER_ID),
                r.get(CONVERSATIONS.GAME_SESSION_ID));
    }

    /** Does anybody still have this message unread? (Quiet history inserted by an admin has no unread receipts.) */
    public boolean hasUnreadReceipts(long messageId) {
        return dsl.fetchExists(MESSAGE_RECEIPTS,
                MESSAGE_RECEIPTS.MESSAGE_ID.eq(messageId).and(MESSAGE_RECEIPTS.READ_AT.isNull()));
    }

    public long maxId() {
        Long v = dsl.select(DSL.max(MESSAGES.ID)).from(MESSAGES).fetchOne(0, Long.class);
        return v == null ? 0 : v;
    }

    /** Looks at the next batch of message ids after {@code cursor}; returns the new cursor and which ones are scripted. */
    public Scan scanAfter(long cursor) {
        var rows = dsl.select(MESSAGES.ID, MESSAGES.IS_SCRIPTED)
                .from(MESSAGES)
                .where(MESSAGES.ID.gt(cursor))
                .orderBy(MESSAGES.ID.asc())
                .limit(200)
                .fetch();
        long c = cursor;
        List<Long> scripted = new ArrayList<>();
        for (Record r : rows) {
            c = r.get(MESSAGES.ID);
            if (Fmt.bool(r.get(MESSAGES.IS_SCRIPTED))) scripted.add(c);
        }
        return new Scan(c, scripted);
    }

    // ------------------------------------------------------------ attachments

    /** The image bytes, only if the viewer is a member of the message's conversation. */
    public AttachmentBlob attachment(long attachmentId, long viewerId) {
        Record r = dsl.select(ATTACHMENTS.MIME_TYPE, ATTACHMENTS.FILE_NAME, ATTACHMENTS.DATA)
                .from(ATTACHMENTS)
                .join(MESSAGES).on(MESSAGES.ID.eq(ATTACHMENTS.MESSAGE_ID))
                .join(CONVERSATION_MEMBERS).on(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(MESSAGES.CONVERSATION_ID))
                .where(ATTACHMENTS.ID.eq(attachmentId))
                .and(CONVERSATION_MEMBERS.USER_ID.eq(viewerId))
                .fetchOne();
        return r == null ? null
                : new AttachmentBlob(r.get(ATTACHMENTS.MIME_TYPE), r.get(ATTACHMENTS.FILE_NAME), r.get(ATTACHMENTS.DATA));
    }
}
