package org.chatsim.chat.repo;

import org.chatsim.chat.dto.Dto;
import org.chatsim.chat.util.Fmt;
import org.chatsim.common.db.Db;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;

import java.time.Instant;
import java.util.List;

import static org.chatsim.common.jooq.Tables.GAME_SESSIONS;
import static org.chatsim.common.jooq.Tables.USERS;
import static org.chatsim.common.jooq.Tables.USER_AVATARS;

public final class UserRepository {

    public record LoginRow(long userId, long sessionId, String sessionCode, String username, String displayName,
                           String passwordHash, boolean userActive, String sessionStatus) {
        public boolean mayLogin() {
            return userActive && "active".equals(sessionStatus);
        }
    }

    public record Avatar(String mime, byte[] data) {}

    private final DSLContext dsl;

    public UserRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    // ------------------------------------------------------------------ login

    public LoginRow findForLogin(String sessionCode, String username) {
        return loginRow(GAME_SESSIONS.CODE.eq(sessionCode).and(USERS.USERNAME.eq(username)));
    }

    public LoginRow findByQrToken(String token) {
        return loginRow(USERS.QR_TOKEN.eq(token));
    }

    private LoginRow loginRow(Condition where) {
        Record r = dsl.select(USERS.ID, USERS.GAME_SESSION_ID, GAME_SESSIONS.CODE, USERS.USERNAME,
                        USERS.DISPLAY_NAME, USERS.PASSWORD_HASH, USERS.IS_ACTIVE, GAME_SESSIONS.STATUS)
                .from(USERS)
                .join(GAME_SESSIONS).on(GAME_SESSIONS.ID.eq(USERS.GAME_SESSION_ID))
                .where(where)
                .fetchOne();
        if (r == null) return null;
        return new LoginRow(r.get(USERS.ID), r.get(USERS.GAME_SESSION_ID), r.get(GAME_SESSIONS.CODE),
                r.get(USERS.USERNAME), r.get(USERS.DISPLAY_NAME), r.get(USERS.PASSWORD_HASH),
                Fmt.bool(r.get(USERS.IS_ACTIVE)), r.get(GAME_SESSIONS.STATUS));
    }

    public void touchLogin(long userId) {
        dsl.update(USERS).set(USERS.LAST_LOGIN_AT, Db.utc(Instant.now())).where(USERS.ID.eq(userId)).execute();
    }

    /** Active user in an active session? Re-checked periodically by the AuthFilter. */
    public boolean isAllowed(long userId) {
        return dsl.fetchExists(
                dsl.selectOne().from(USERS)
                        .join(GAME_SESSIONS).on(GAME_SESSIONS.ID.eq(USERS.GAME_SESSION_ID))
                        .where(USERS.ID.eq(userId))
                        .and(USERS.IS_ACTIVE.eq(true))
                        .and(GAME_SESSIONS.STATUS.eq("active")));
    }

    // --------------------------------------------------------------- directory

    public List<Dto.Contact> contacts(long sessionId, long exceptUserId) {
        return dsl.select(USERS.ID, USERS.DISPLAY_NAME, USERS.ABOUT, USER_AVATARS.UPDATED_AT)
                .from(USERS)
                .leftJoin(USER_AVATARS).on(USER_AVATARS.USER_ID.eq(USERS.ID))
                .where(USERS.GAME_SESSION_ID.eq(sessionId))
                .and(USERS.IS_ACTIVE.eq(true))
                .and(USERS.ID.ne(exceptUserId))
                .orderBy(USERS.DISPLAY_NAME)
                .fetch(r -> new Dto.Contact(r.get(USERS.ID), r.get(USERS.DISPLAY_NAME), r.get(USERS.ABOUT),
                        Fmt.epochMillis(r.get(USER_AVATARS.UPDATED_AT))));
    }

    public Dto.Contact profile(long userId) {
        return dsl.select(USERS.ID, USERS.DISPLAY_NAME, USERS.ABOUT, USER_AVATARS.UPDATED_AT)
                .from(USERS)
                .leftJoin(USER_AVATARS).on(USER_AVATARS.USER_ID.eq(USERS.ID))
                .where(USERS.ID.eq(userId))
                .fetchOne(r -> new Dto.Contact(r.get(USERS.ID), r.get(USERS.DISPLAY_NAME), r.get(USERS.ABOUT),
                        Fmt.epochMillis(r.get(USER_AVATARS.UPDATED_AT))));
    }

    /** Policy hook: today anyone in the same session may message anyone else. Restrict here if needed. */
    public boolean canMessage(long sessionId, long a, long b) {
        if (a == b) return false;
        return dsl.fetchCount(USERS, USERS.ID.in(a, b)
                .and(USERS.GAME_SESSION_ID.eq(sessionId))
                .and(USERS.IS_ACTIVE.eq(true))) == 2;
    }

    // ---------------------------------------------------------------- settings

    public void updateProfile(long userId, String displayName, String about) {
        dsl.update(USERS)
                .set(USERS.DISPLAY_NAME, displayName)
                .set(USERS.ABOUT, about)
                .where(USERS.ID.eq(userId))
                .execute();
    }

    public String passwordHash(long userId) {
        return dsl.select(USERS.PASSWORD_HASH).from(USERS).where(USERS.ID.eq(userId)).fetchOne(USERS.PASSWORD_HASH);
    }

    public void updatePasswordHash(long userId, String hash) {
        dsl.update(USERS).set(USERS.PASSWORD_HASH, hash).where(USERS.ID.eq(userId)).execute();
    }

    // ----------------------------------------------------------------- avatars

    /** Only returns avatars of users in the viewer's own game session. */
    public Avatar avatar(long viewerSessionId, long userId) {
        Record r = dsl.select(USER_AVATARS.MIME_TYPE, USER_AVATARS.DATA)
                .from(USER_AVATARS)
                .join(USERS).on(USERS.ID.eq(USER_AVATARS.USER_ID))
                .where(USER_AVATARS.USER_ID.eq(userId))
                .and(USERS.GAME_SESSION_ID.eq(viewerSessionId))
                .fetchOne();
        return r == null ? null : new Avatar(r.get(USER_AVATARS.MIME_TYPE), r.get(USER_AVATARS.DATA));
    }

    public void setAvatar(long userId, String mime, byte[] data) {
        var now = Db.utc(Instant.now());
        dsl.insertInto(USER_AVATARS)
                .set(USER_AVATARS.USER_ID, userId)
                .set(USER_AVATARS.MIME_TYPE, mime)
                .set(USER_AVATARS.DATA, data)
                .set(USER_AVATARS.UPDATED_AT, now)
                .onDuplicateKeyUpdate()
                .set(USER_AVATARS.MIME_TYPE, mime)
                .set(USER_AVATARS.DATA, data)
                .set(USER_AVATARS.UPDATED_AT, now)
                .execute();
    }
}
