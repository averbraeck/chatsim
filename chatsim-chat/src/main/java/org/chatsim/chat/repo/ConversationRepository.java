package org.chatsim.chat.repo;

import org.chatsim.chat.dto.Dto;
import org.chatsim.chat.util.Fmt;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.chatsim.common.jooq.Tables.CONVERSATIONS;
import static org.chatsim.common.jooq.Tables.CONVERSATION_MEMBERS;
import static org.chatsim.common.jooq.Tables.MESSAGES;
import static org.chatsim.common.jooq.Tables.MESSAGE_RECEIPTS;
import static org.chatsim.common.jooq.Tables.USERS;
import static org.chatsim.common.jooq.Tables.USER_AVATARS;
import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.max;

public final class ConversationRepository {

    private final DSLContext dsl;

    public ConversationRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public boolean isMember(long convId, long userId) {
        return dsl.fetchExists(CONVERSATION_MEMBERS,
                CONVERSATION_MEMBERS.CONVERSATION_ID.eq(convId).and(CONVERSATION_MEMBERS.USER_ID.eq(userId)));
    }

    public List<Long> memberIds(long convId) {
        return dsl.select(CONVERSATION_MEMBERS.USER_ID)
                .from(CONVERSATION_MEMBERS)
                .where(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(convId))
                .fetch(CONVERSATION_MEMBERS.USER_ID);
    }

    /** Header data of a conversation incl. members; caller must have checked membership. */
    public Dto.ConversationInfo info(long convId) {
        Record c = dsl.select(CONVERSATIONS.TYPE, CONVERSATIONS.TITLE)
                .from(CONVERSATIONS).where(CONVERSATIONS.ID.eq(convId)).fetchOne();
        if (c == null) return null;
        List<Dto.Member> members = dsl
                .select(USERS.ID, USERS.DISPLAY_NAME, USERS.ABOUT, USER_AVATARS.UPDATED_AT)
                .from(CONVERSATION_MEMBERS)
                .join(USERS).on(USERS.ID.eq(CONVERSATION_MEMBERS.USER_ID))
                .leftJoin(USER_AVATARS).on(USER_AVATARS.USER_ID.eq(USERS.ID))
                .where(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(convId))
                .orderBy(USERS.DISPLAY_NAME)
                .fetch(r -> new Dto.Member(r.get(USERS.ID), r.get(USERS.DISPLAY_NAME), r.get(USERS.ABOUT),
                        Fmt.epochMillis(r.get(USER_AVATARS.UPDATED_AT))));
        return new Dto.ConversationInfo(convId, c.get(CONVERSATIONS.TYPE), c.get(CONVERSATIONS.TITLE), members);
    }

    /** Returns the existing direct chat of the pair or creates it (race-safe thanks to uq_conv_direct_key). */
    public long ensureDirect(long sessionId, long a, long b) {
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        String key = low + ":" + high;
        Long existing = findDirect(key);
        if (existing != null) return existing;
        try {
            return dsl.transactionResult(cfg -> {
                DSLContext tx = DSL.using(cfg);
                long id = tx.insertInto(CONVERSATIONS)
                        .set(CONVERSATIONS.GAME_SESSION_ID, sessionId)
                        .set(CONVERSATIONS.TYPE, "direct")
                        .set(CONVERSATIONS.DIRECT_KEY, key)
                        .returning(CONVERSATIONS.ID).fetchOne().get(CONVERSATIONS.ID);
                tx.insertInto(CONVERSATION_MEMBERS, CONVERSATION_MEMBERS.CONVERSATION_ID,
                                CONVERSATION_MEMBERS.USER_ID, CONVERSATION_MEMBERS.GAME_SESSION_ID)
                        .values(id, low, sessionId)
                        .values(id, high, sessionId)
                        .execute();
                return id;
            });
        } catch (DataAccessException e) {      // someone created the same pair concurrently
            Long again = findDirect(key);
            if (again != null) return again;
            throw e;
        }
    }

    private Long findDirect(String key) {
        return dsl.select(CONVERSATIONS.ID).from(CONVERSATIONS)
                .where(CONVERSATIONS.DIRECT_KEY.eq(key)).fetchOne(CONVERSATIONS.ID);
    }

    /**
     * Chat list of a user, newest activity first: partner/title, last message, unread count.
     * Four small bulk queries instead of N+1. onlyConvId restricts the result to one conversation.
     */
    public List<Dto.Conversation> listForUser(long userId, Long onlyConvId) {
        Condition cond = CONVERSATION_MEMBERS.USER_ID.eq(userId);
        if (onlyConvId != null) cond = cond.and(CONVERSATIONS.ID.eq(onlyConvId));

        var convs = dsl.select(CONVERSATIONS.ID, CONVERSATIONS.TYPE, CONVERSATIONS.TITLE, CONVERSATIONS.CREATED_AT)
                .from(CONVERSATIONS)
                .join(CONVERSATION_MEMBERS).on(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(CONVERSATIONS.ID))
                .where(cond)
                .fetch();
        if (convs.isEmpty()) return List.of();
        List<Long> ids = convs.getValues(CONVERSATIONS.ID);

        // last message per conversation
        Field<Long> lastId = max(MESSAGES.ID).as("last_id");
        Map<Long, Long> lastIds = dsl.select(MESSAGES.CONVERSATION_ID, lastId)
                .from(MESSAGES).where(MESSAGES.CONVERSATION_ID.in(ids))
                .groupBy(MESSAGES.CONVERSATION_ID)
                .fetchMap(MESSAGES.CONVERSATION_ID, lastId);
        Map<Long, Record> lastMsgs = new HashMap<>();
        if (!lastIds.isEmpty()) {
            lastMsgs.putAll(dsl.select(MESSAGES.ID, MESSAGES.CONVERSATION_ID, MESSAGES.SENDER_ID,
                            USERS.DISPLAY_NAME, MESSAGES.MSG_TYPE, MESSAGES.BODY, MESSAGES.CREATED_AT,
                            MESSAGES.GAME_TIME)
                    .from(MESSAGES)
                    .join(USERS).on(USERS.ID.eq(MESSAGES.SENDER_ID))
                    .where(MESSAGES.ID.in(lastIds.values()))
                    .fetchMap(MESSAGES.CONVERSATION_ID));
        }

        // unread count per conversation = my receipts without read_at
        Field<Integer> cnt = count().as("cnt");
        Map<Long, Integer> unread = dsl.select(MESSAGES.CONVERSATION_ID, cnt)
                .from(MESSAGE_RECEIPTS)
                .join(MESSAGES).on(MESSAGES.ID.eq(MESSAGE_RECEIPTS.MESSAGE_ID))
                .where(MESSAGE_RECEIPTS.USER_ID.eq(userId))
                .and(MESSAGE_RECEIPTS.READ_AT.isNull())
                .and(MESSAGES.CONVERSATION_ID.in(ids))
                .groupBy(MESSAGES.CONVERSATION_ID)
                .fetchMap(MESSAGES.CONVERSATION_ID, cnt);

        // the other person of every direct chat
        List<Long> directIds = new ArrayList<>();
        for (Record c : convs) if ("direct".equals(c.get(CONVERSATIONS.TYPE))) directIds.add(c.get(CONVERSATIONS.ID));
        Map<Long, Record> partners = new HashMap<>();
        if (!directIds.isEmpty()) {
            partners.putAll(dsl.select(CONVERSATION_MEMBERS.CONVERSATION_ID, USERS.ID, USERS.DISPLAY_NAME,
                            USERS.ABOUT, USER_AVATARS.UPDATED_AT)
                    .from(CONVERSATION_MEMBERS)
                    .join(USERS).on(USERS.ID.eq(CONVERSATION_MEMBERS.USER_ID))
                    .leftJoin(USER_AVATARS).on(USER_AVATARS.USER_ID.eq(USERS.ID))
                    .where(CONVERSATION_MEMBERS.CONVERSATION_ID.in(directIds))
                    .and(CONVERSATION_MEMBERS.USER_ID.ne(userId))
                    .fetchMap(CONVERSATION_MEMBERS.CONVERSATION_ID));
        }

        record Row(Dto.Conversation dto, LocalDateTime sortKey) {}
        List<Row> rows = new ArrayList<>();
        for (Record c : convs) {
            long id = c.get(CONVERSATIONS.ID);
            String type = c.get(CONVERSATIONS.TYPE);
            String title = c.get(CONVERSATIONS.TITLE);
            Long partnerId = null;
            Long avatarV = null;
            String about = null;
            Record p = partners.get(id);
            if (p != null) {
                title = p.get(USERS.DISPLAY_NAME);
                partnerId = p.get(USERS.ID);
                about = p.get(USERS.ABOUT);
                avatarV = Fmt.epochMillis(p.get(USER_AVATARS.UPDATED_AT));
            }
            Record m = lastMsgs.get(id);
            LocalDateTime sortKey = c.get(CONVERSATIONS.CREATED_AT);
            Long lastSender = null;
            String lastSenderName = null, lastType = null, lastBody = null, lastAt = null, lastGameAt = null;
            if (m != null) {
                lastSender = m.get(MESSAGES.SENDER_ID);
                lastSenderName = m.get(USERS.DISPLAY_NAME);
                lastType = m.get(MESSAGES.MSG_TYPE);
                lastBody = m.get(MESSAGES.BODY);
                sortKey = m.get(MESSAGES.CREATED_AT);
                lastAt = Fmt.iso(sortKey);
                lastGameAt = Fmt.iso(m.get(MESSAGES.GAME_TIME));
            }
            rows.add(new Row(new Dto.Conversation(id, type, title, partnerId, avatarV, about,
                    lastSender, lastSenderName, lastType, lastBody, lastAt, lastGameAt,
                    unread.getOrDefault(id, 0)), sortKey));
        }
        rows.sort(Comparator.comparing(Row::sortKey).reversed());
        return rows.stream().map(Row::dto).toList();
    }
}
