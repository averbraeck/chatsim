package org.chatsim.admin.repo;

import org.chatsim.admin.util.Rows;
import org.chatsim.admin.util.T;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.chatsim.common.jooq.Tables.CONVERSATIONS;
import static org.chatsim.common.jooq.Tables.GAME_SESSIONS;
import static org.chatsim.common.jooq.Tables.MESSAGES;
import static org.chatsim.common.jooq.Tables.USERS;
import static org.jooq.impl.DSL.coalesce;

public final class SessionRepo {

    private final DSLContext dsl;

    public SessionRepo(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** Dashboard rows with user / chat / message counts. */
    public List<Map<String, Object>> list() {
        Field<Integer> users = DSL.selectCount().from(USERS)
                .where(USERS.GAME_SESSION_ID.eq(GAME_SESSIONS.ID)).asField("n_users");
        Field<Integer> chats = DSL.selectCount().from(CONVERSATIONS)
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(GAME_SESSIONS.ID)).asField("n_chats");
        Field<Integer> msgs = DSL.selectCount().from(MESSAGES)
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(GAME_SESSIONS.ID)).asField("n_msgs");
        return dsl.select(GAME_SESSIONS.ID, GAME_SESSIONS.CODE, GAME_SESSIONS.NAME, GAME_SESSIONS.STATUS,
                        GAME_SESSIONS.CREATED_AT, users, chats, msgs)
                .from(GAME_SESSIONS)
                .orderBy(GAME_SESSIONS.ID.desc())
                .fetch(r -> Rows.of("id", r.get(GAME_SESSIONS.ID), "code", r.get(GAME_SESSIONS.CODE),
                        "name", r.get(GAME_SESSIONS.NAME), "status", r.get(GAME_SESSIONS.STATUS),
                        "created", T.show(r.get(GAME_SESSIONS.CREATED_AT)),
                        "users", r.get(users), "chats", r.get(chats), "messages", r.get(msgs)));
    }

    /** Full session row incl. counts, in the shape the forms need; null if it does not exist. */
    public Map<String, Object> get(long id) {
        Record r = dsl.select().from(GAME_SESSIONS).where(GAME_SESSIONS.ID.eq(id)).fetchOne();
        if (r == null) return null;
        int nUsers = dsl.fetchCount(USERS, USERS.GAME_SESSION_ID.eq(id));
        int nChats = dsl.fetchCount(CONVERSATIONS, CONVERSATIONS.GAME_SESSION_ID.eq(id));
        int nMsgs = dsl.fetchCount(dsl.selectOne().from(MESSAGES)
                .join(CONVERSATIONS).on(CONVERSATIONS.ID.eq(MESSAGES.CONVERSATION_ID))
                .where(CONVERSATIONS.GAME_SESSION_ID.eq(id)));
        return Rows.of(
                "id", r.get(GAME_SESSIONS.ID), "code", r.get(GAME_SESSIONS.CODE), "name", r.get(GAME_SESSIONS.NAME),
                "description", r.get(GAME_SESSIONS.DESCRIPTION), "status", r.get(GAME_SESSIONS.STATUS),
                "clockMode", r.get(GAME_SESSIONS.CLOCK_MODE),
                "gameStart", T.input(r.get(GAME_SESSIONS.GAME_START)),
                "realStart", T.input(r.get(GAME_SESSIONS.CLOCK_REAL_START)),
                "speed", r.get(GAME_SESSIONS.CLOCK_SPEED),
                "created", T.show(r.get(GAME_SESSIONS.CREATED_AT)),
                "started", T.show(r.get(GAME_SESSIONS.STARTED_AT)), "ended", T.show(r.get(GAME_SESSIONS.ENDED_AT)),
                "nUsers", nUsers, "nChats", nChats, "nMessages", nMsgs);
    }

    public boolean codeTaken(String code, long exceptId) {
        return dsl.fetchExists(GAME_SESSIONS, GAME_SESSIONS.CODE.eq(code).and(GAME_SESSIONS.ID.ne(exceptId)));
    }

    public long create(String code, String name, String description) {
        return dsl.insertInto(GAME_SESSIONS)
                .set(GAME_SESSIONS.CODE, code).set(GAME_SESSIONS.NAME, name).set(GAME_SESSIONS.DESCRIPTION, description)
                .returning(GAME_SESSIONS.ID).fetchOne().get(GAME_SESSIONS.ID);
    }

    public void update(long id, String code, String name, String description) {
        dsl.update(GAME_SESSIONS).set(GAME_SESSIONS.CODE, code).set(GAME_SESSIONS.NAME, name)
                .set(GAME_SESSIONS.DESCRIPTION, description).where(GAME_SESSIONS.ID.eq(id)).execute();
    }

    /** preparing | active | closed; stamps started_at the first time it becomes active, ended_at when closed. */
    public void setStatus(long id, String status) {
        LocalDateTime now = T.now();
        if ("active".equals(status)) {
            dsl.update(GAME_SESSIONS).set(GAME_SESSIONS.STATUS, status)
                    .set(GAME_SESSIONS.STARTED_AT, coalesce(GAME_SESSIONS.STARTED_AT, now))
                    .set(GAME_SESSIONS.ENDED_AT, (LocalDateTime) null)
                    .where(GAME_SESSIONS.ID.eq(id)).execute();
        } else if ("closed".equals(status)) {
            dsl.update(GAME_SESSIONS).set(GAME_SESSIONS.STATUS, status).set(GAME_SESSIONS.ENDED_AT, now)
                    .where(GAME_SESSIONS.ID.eq(id)).execute();
        } else {
            dsl.update(GAME_SESSIONS).set(GAME_SESSIONS.STATUS, status).where(GAME_SESSIONS.ID.eq(id)).execute();
        }
    }

    public void setClock(long id, String mode, LocalDateTime gameStart, LocalDateTime realStart, double speed) {
        dsl.update(GAME_SESSIONS).set(GAME_SESSIONS.CLOCK_MODE, mode)
                .set(GAME_SESSIONS.GAME_START, gameStart).set(GAME_SESSIONS.CLOCK_REAL_START, realStart)
                .set(GAME_SESSIONS.CLOCK_SPEED, speed)
                .where(GAME_SESSIONS.ID.eq(id)).execute();
    }
}
