package org.chatsim.admin.repo;

import org.chatsim.admin.util.Rows;
import org.chatsim.admin.util.T;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.chatsim.common.jooq.Tables.CONVERSATIONS;
import static org.chatsim.common.jooq.Tables.CONVERSATION_MEMBERS;
import static org.chatsim.common.jooq.Tables.MESSAGES;
import static org.chatsim.common.jooq.Tables.MESSAGE_RECEIPTS;
import static org.chatsim.common.jooq.Tables.USERS;
import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.max;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.val;

public final class ChatRepo {

    private final DSLContext dsl;

    public ChatRepo(DSLContext dsl) {
        this.dsl = dsl;
    }

    // ----------------------------------------------------------------- listing

    /** conversation id -> label: the title of a group, "alice ↔ bob" for a direct chat. */
    public Map<Long, String> labels(long sid) {
        Map<Long, List<String>> members = membersByConv(sid);
        Map<Long, String> out = new LinkedHashMap<>();
        for (Record c : dsl.select(CONVERSATIONS.ID, CONVERSATIONS.TYPE, CONVERSATIONS.TITLE).from(CONVERSATIONS)
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(sid)).orderBy(CONVERSATIONS.ID).fetch()) {
            long id = c.get(CONVERSATIONS.ID);
            out.put(id, label(c.get(CONVERSATIONS.TYPE), c.get(CONVERSATIONS.TITLE), members.getOrDefault(id, List.of())));
        }
        return out;
    }

    private static String label(String type, String title, List<String> usernames) {
        return "group".equals(type) ? title : String.join(" \u2194 ", usernames);
    }

    private Map<Long, List<String>> membersByConv(long sid) {
        Map<Long, List<String>> members = new HashMap<>();
        for (Record r : dsl.select(CONVERSATION_MEMBERS.CONVERSATION_ID, USERS.USERNAME)
                .from(CONVERSATION_MEMBERS).join(USERS).on(USERS.ID.eq(CONVERSATION_MEMBERS.USER_ID))
                .where(CONVERSATION_MEMBERS.GAME_SESSION_ID.eq(sid)).orderBy(USERS.USERNAME).fetch()) {
            members.computeIfAbsent(r.get(CONVERSATION_MEMBERS.CONVERSATION_ID), k -> new ArrayList<>()).add(r.get(USERS.USERNAME));
        }
        return members;
    }

    public List<Map<String, Object>> list(long sid) {
        Map<Long, List<String>> members = membersByConv(sid);
        Field<Integer> n = count().as("n");
        Field<LocalDateTime> last = max(MESSAGES.CREATED_AT).as("last");
        Map<Long, Record> stats = new HashMap<>();
        stats.putAll(dsl.select(MESSAGES.CONVERSATION_ID, n, last).from(MESSAGES)
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(sid)).groupBy(MESSAGES.CONVERSATION_ID)
                .fetchMap(MESSAGES.CONVERSATION_ID));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Record c : dsl.select(CONVERSATIONS.ID, CONVERSATIONS.TYPE, CONVERSATIONS.TITLE).from(CONVERSATIONS)
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(sid)).orderBy(CONVERSATIONS.ID).fetch()) {
            long id = c.get(CONVERSATIONS.ID);
            List<String> m = members.getOrDefault(id, List.of());
            Record st = stats.get(id);
            out.add(Rows.of("id", id, "type", c.get(CONVERSATIONS.TYPE),
                    "label", label(c.get(CONVERSATIONS.TYPE), c.get(CONVERSATIONS.TITLE), m),
                    "members", String.join(", ", m), "nMembers", m.size(),
                    "messages", st == null ? 0 : st.get(n), "last", st == null ? "" : T.show(st.get(last))));
        }
        return out;
    }

    /** Conversation of this session with its members; null if it does not exist or belongs to another session. */
    public Map<String, Object> get(long sid, long cid) {
        Record c = dsl.select(CONVERSATIONS.ID, CONVERSATIONS.TYPE, CONVERSATIONS.TITLE).from(CONVERSATIONS)
                .where(CONVERSATIONS.ID.eq(cid)).and(CONVERSATIONS.GAME_SESSION_ID.eq(sid)).fetchOne();
        if (c == null) return null;
        List<Map<String, Object>> members = dsl.select(USERS.ID, USERS.USERNAME, USERS.DISPLAY_NAME, USERS.IS_NPC)
                .from(CONVERSATION_MEMBERS).join(USERS).on(USERS.ID.eq(CONVERSATION_MEMBERS.USER_ID))
                .where(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(cid)).orderBy(USERS.USERNAME)
                .fetch(r -> Rows.of("id", r.get(USERS.ID), "username", r.get(USERS.USERNAME),
                        "displayName", r.get(USERS.DISPLAY_NAME), "npc", Rows.bool(r.get(USERS.IS_NPC))));
        List<String> names = new ArrayList<>();
        for (Map<String, Object> m : members) names.add((String) m.get("username"));
        return Rows.of("id", cid, "type", c.get(CONVERSATIONS.TYPE),
                "label", label(c.get(CONVERSATIONS.TYPE), c.get(CONVERSATIONS.TITLE), names), "members", members);
    }

    // ---------------------------------------------------------------- creating

    private void requireUsersInSession(long sid, Collection<Long> userIds) {
        if (userIds.isEmpty() || dsl.fetchCount(USERS, USERS.ID.in(userIds).and(USERS.GAME_SESSION_ID.eq(sid))) != userIds.size()) {
            throw new IllegalArgumentException("Unknown user in the selection");
        }
    }

    public long createGroup(long sid, String title, Collection<Long> memberIds) {
        if (memberIds.size() < 2) throw new IllegalArgumentException("A group needs at least two members");
        requireUsersInSession(sid, memberIds);
        return dsl.transactionResult(cfg -> {
            DSLContext tx = DSL.using(cfg);
            long id = tx.insertInto(CONVERSATIONS).set(CONVERSATIONS.GAME_SESSION_ID, sid)
                    .set(CONVERSATIONS.TYPE, "group").set(CONVERSATIONS.TITLE, title)
                    .returning(CONVERSATIONS.ID).fetchOne().get(CONVERSATIONS.ID);
            for (long uid : memberIds) insertMember(tx, id, uid, sid);
            return id;
        });
    }

    private static void insertMember(DSLContext tx, long cid, long uid, long sid) {
        tx.insertInto(CONVERSATION_MEMBERS)
                .set(CONVERSATION_MEMBERS.CONVERSATION_ID, cid).set(CONVERSATION_MEMBERS.USER_ID, uid)
                .set(CONVERSATION_MEMBERS.GAME_SESSION_ID, sid)
                .onDuplicateKeyIgnore().execute();
    }

    /** Opens (creates if needed) the one direct chat between two users of the session. */
    public long ensureDirect(long sid, long a, long b) {
        if (a == b) throw new IllegalArgumentException("Pick two different users");
        requireUsersInSession(sid, List.of(a, b));
        long low = Math.min(a, b), high = Math.max(a, b);
        String key = low + ":" + high;
        Long existing = dsl.select(CONVERSATIONS.ID).from(CONVERSATIONS).where(CONVERSATIONS.DIRECT_KEY.eq(key))
                .fetchOne(CONVERSATIONS.ID);
        if (existing != null) return existing;
        try {
            return dsl.transactionResult(cfg -> {
                DSLContext tx = DSL.using(cfg);
                long id = tx.insertInto(CONVERSATIONS).set(CONVERSATIONS.GAME_SESSION_ID, sid)
                        .set(CONVERSATIONS.TYPE, "direct").set(CONVERSATIONS.DIRECT_KEY, key)
                        .returning(CONVERSATIONS.ID).fetchOne().get(CONVERSATIONS.ID);
                insertMember(tx, id, low, sid);
                insertMember(tx, id, high, sid);
                return id;
            });
        } catch (DataAccessException e) {
            Long again = dsl.select(CONVERSATIONS.ID).from(CONVERSATIONS).where(CONVERSATIONS.DIRECT_KEY.eq(key))
                    .fetchOne(CONVERSATIONS.ID);
            if (again != null) return again;
            throw e;
        }
    }

    /** Adds members to a group. (Removing members is deliberately not possible: messages reference them.) */
    public void addMembers(long sid, long cid, Collection<Long> userIds) {
        Map<String, Object> conv = get(sid, cid);
        if (conv == null) throw new IllegalArgumentException("Unknown conversation");
        if (!"group".equals(conv.get("type"))) throw new IllegalArgumentException("Members can only be added to groups");
        requireUsersInSession(sid, userIds);
        dsl.transaction(cfg -> {
            DSLContext tx = DSL.using(cfg);
            for (long uid : userIds) insertMember(tx, cid, uid, sid);
        });
    }

    public boolean isMember(long cid, long uid) {
        return dsl.fetchExists(CONVERSATION_MEMBERS,
                CONVERSATION_MEMBERS.CONVERSATION_ID.eq(cid).and(CONVERSATION_MEMBERS.USER_ID.eq(uid)));
    }

    // ------------------------------------------------------- scripted messages

    /**
     * Inserts an admin-made message (is_scripted = 1) from a member of the conversation, plus receipts for the others.
     * readByOthers = true: the others have already read it (pre-filled history, nothing unread);
     * false: they see it as new and unread (the chat app pushes it live to whoever is online).
     * Messages are ordered by insertion, so add backdated history in chronological order.
     */
    public long addScripted(long cid, long senderId, String body, LocalDateTime utc, LocalDateTime game, boolean readByOthers) {
        if (!isMember(cid, senderId)) throw new IllegalArgumentException("The sender is not a member of this conversation");
        return dsl.transactionResult(cfg -> {
            DSLContext tx = DSL.using(cfg);
            long id = tx.insertInto(MESSAGES)
                    .set(MESSAGES.CONVERSATION_ID, cid).set(MESSAGES.SENDER_ID, senderId)
                    .set(MESSAGES.MSG_TYPE, "text").set(MESSAGES.BODY, body).set(MESSAGES.IS_SCRIPTED, true)
                    .set(MESSAGES.CREATED_AT, utc).set(MESSAGES.GAME_TIME, game)
                    .returning(MESSAGES.ID).fetchOne().get(MESSAGES.ID);
            if (readByOthers) {
                tx.insertInto(MESSAGE_RECEIPTS, MESSAGE_RECEIPTS.MESSAGE_ID, MESSAGE_RECEIPTS.USER_ID,
                                MESSAGE_RECEIPTS.DELIVERED_AT, MESSAGE_RECEIPTS.READ_AT,
                                MESSAGE_RECEIPTS.DELIVERED_GAME_TIME, MESSAGE_RECEIPTS.READ_GAME_TIME)
                        .select(select(val(id, MESSAGE_RECEIPTS.MESSAGE_ID), CONVERSATION_MEMBERS.USER_ID,
                                        val(utc, MESSAGE_RECEIPTS.DELIVERED_AT), val(utc, MESSAGE_RECEIPTS.READ_AT),
                                        val(game, MESSAGE_RECEIPTS.DELIVERED_GAME_TIME), val(game, MESSAGE_RECEIPTS.READ_GAME_TIME))
                                .from(CONVERSATION_MEMBERS)
                                .where(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(cid))
                                .and(CONVERSATION_MEMBERS.USER_ID.ne(senderId)))
                        .execute();
            } else {
                tx.insertInto(MESSAGE_RECEIPTS, MESSAGE_RECEIPTS.MESSAGE_ID, MESSAGE_RECEIPTS.USER_ID)
                        .select(select(val(id), CONVERSATION_MEMBERS.USER_ID)
                                .from(CONVERSATION_MEMBERS)
                                .where(CONVERSATION_MEMBERS.CONVERSATION_ID.eq(cid))
                                .and(CONVERSATION_MEMBERS.USER_ID.ne(senderId)))
                        .execute();
            }
            return id;
        });
    }
}
