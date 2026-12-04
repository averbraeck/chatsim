package org.chatsim.admin.repo;

import org.chatsim.admin.util.Rows;
import org.chatsim.admin.util.T;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.chatsim.common.jooq.Tables.USERS;

public final class UserRepo {

    private final DSLContext dsl;

    public UserRepo(DSLContext dsl) {
        this.dsl = dsl;
    }

    public List<Map<String, Object>> list(long sid) {
        return dsl.select(USERS.ID, USERS.USERNAME, USERS.DISPLAY_NAME, USERS.ABOUT, USERS.IS_NPC, USERS.IS_ACTIVE,
                        USERS.QR_TOKEN, USERS.CREATED_AT, USERS.LAST_LOGIN_AT)
                .from(USERS).where(USERS.GAME_SESSION_ID.eq(sid)).orderBy(USERS.USERNAME)
                .fetch(r -> Rows.of("id", r.get(USERS.ID), "username", r.get(USERS.USERNAME),
                        "displayName", r.get(USERS.DISPLAY_NAME), "about", r.get(USERS.ABOUT),
                        "npc", Rows.bool(r.get(USERS.IS_NPC)), "active", Rows.bool(r.get(USERS.IS_ACTIVE)),
                        "hasQr", r.get(USERS.QR_TOKEN) != null,
                        "created", T.show(r.get(USERS.CREATED_AT)), "lastLogin", T.show(r.get(USERS.LAST_LOGIN_AT))));
    }

    public Map<String, Object> get(long sid, long uid) {
        Record r = dsl.select(USERS.ID, USERS.USERNAME, USERS.DISPLAY_NAME, USERS.ABOUT, USERS.IS_NPC,
                        USERS.IS_ACTIVE, USERS.QR_TOKEN, USERS.CREATED_AT, USERS.LAST_LOGIN_AT)
                .from(USERS).where(USERS.ID.eq(uid)).and(USERS.GAME_SESSION_ID.eq(sid)).fetchOne();
        if (r == null) return null;
        return Rows.of("id", r.get(USERS.ID), "username", r.get(USERS.USERNAME),
                "displayName", r.get(USERS.DISPLAY_NAME), "about", r.get(USERS.ABOUT),
                "npc", Rows.bool(r.get(USERS.IS_NPC)), "active", Rows.bool(r.get(USERS.IS_ACTIVE)),
                "hasQr", r.get(USERS.QR_TOKEN) != null,
                "created", T.show(r.get(USERS.CREATED_AT)), "lastLogin", T.show(r.get(USERS.LAST_LOGIN_AT)));
    }

    /** Lower-cased usernames already used in the session. */
    public Set<String> usernames(long sid) {
        Set<String> out = new HashSet<>();
        for (String u : dsl.select(USERS.USERNAME).from(USERS).where(USERS.GAME_SESSION_ID.eq(sid)).fetch(USERS.USERNAME)) {
            out.add(u.toLowerCase());
        }
        return out;
    }

    public long create(long sid, String username, String displayName, String about, String hash, String token, boolean npc) {
        return dsl.insertInto(USERS)
                .set(USERS.GAME_SESSION_ID, sid).set(USERS.USERNAME, username).set(USERS.DISPLAY_NAME, displayName)
                .set(USERS.ABOUT, about).set(USERS.PASSWORD_HASH, hash).set(USERS.QR_TOKEN, token)
                .set(USERS.IS_NPC, npc)
                .returning(USERS.ID).fetchOne().get(USERS.ID);
    }

    public void update(long sid, long uid, String displayName, String about, boolean npc, boolean active) {
        dsl.update(USERS).set(USERS.DISPLAY_NAME, displayName).set(USERS.ABOUT, about)
                .set(USERS.IS_NPC, npc).set(USERS.IS_ACTIVE, active)
                .where(USERS.ID.eq(uid)).and(USERS.GAME_SESSION_ID.eq(sid)).execute();
    }

    public void setPassword(long sid, long uid, String hash) {
        dsl.update(USERS).set(USERS.PASSWORD_HASH, hash)
                .where(USERS.ID.eq(uid)).and(USERS.GAME_SESSION_ID.eq(sid)).execute();
    }

    /** token = null disables QR login for the user; a new token invalidates the old QR code. */
    public void setToken(long sid, long uid, String token) {
        dsl.update(USERS).set(USERS.QR_TOKEN, token)
                .where(USERS.ID.eq(uid)).and(USERS.GAME_SESSION_ID.eq(sid)).execute();
    }

    public String token(long uid) {
        return dsl.select(USERS.QR_TOKEN).from(USERS).where(USERS.ID.eq(uid)).fetchOne(USERS.QR_TOKEN);
    }

    /** Users that have a QR token, for the printable cards (NPCs only when asked). onlyUid restricts to one user. */
    public List<Map<String, Object>> forCards(long sid, boolean includeNpc, Long onlyUid) {
        Condition c = USERS.GAME_SESSION_ID.eq(sid).and(USERS.QR_TOKEN.isNotNull()).and(USERS.IS_ACTIVE.eq(true));
        if (!includeNpc) c = c.and(USERS.IS_NPC.eq(false));
        if (onlyUid != null) c = c.and(USERS.ID.eq(onlyUid));
        return dsl.select(USERS.ID, USERS.USERNAME, USERS.DISPLAY_NAME).from(USERS).where(c).orderBy(USERS.USERNAME)
                .fetch(r -> Rows.of("uid", r.get(USERS.ID), "username", r.get(USERS.USERNAME),
                        "displayName", r.get(USERS.DISPLAY_NAME), "hasQr", true, "password", null));
    }
}
