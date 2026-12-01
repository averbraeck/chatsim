package org.chatsim.chat.repo;

import org.chatsim.chat.util.Fmt;
import org.chatsim.common.db.Db;
import org.jooq.DSLContext;

import java.time.Instant;

import static org.chatsim.common.jooq.Tables.LOGIN_EVENTS;

public final class AuditRepository {

    private final DSLContext dsl;

    public AuditRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** event: login_password | login_qr | login_failed | logout. sessionId/userId may be null. */
    public void log(Long sessionId, Long userId, String usernameTried, String event, String ip, String userAgent) {
        dsl.insertInto(LOGIN_EVENTS)
                .set(LOGIN_EVENTS.GAME_SESSION_ID, sessionId)
                .set(LOGIN_EVENTS.USER_ID, userId)
                .set(LOGIN_EVENTS.USERNAME_TRIED, Fmt.truncate(usernameTried, 50))
                .set(LOGIN_EVENTS.EVENT, event)
                .set(LOGIN_EVENTS.IP, Fmt.truncate(ip, 45))
                .set(LOGIN_EVENTS.USER_AGENT, Fmt.truncate(userAgent, 255))
                .set(LOGIN_EVENTS.CREATED_AT, Db.utc(Instant.now()))
                .execute();
    }
}
