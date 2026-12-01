package org.chatsim.common.time;

import org.chatsim.common.db.Db;
import org.jooq.DSLContext;

import java.util.concurrent.ConcurrentHashMap;

import static org.chatsim.common.jooq.Tables.GAME_SESSIONS;

/**
 * One game clock per game session, read from the game_sessions table and cached briefly, so an
 * admin who edits a session's clock sees it applied in the chat app within {@code ttlMillis}.
 * Use {@code forSession(sessionId).gameNow()} whenever a message or receipt is stamped.
 */
public final class GameClockRegistry {

    private record Entry(GameClock clock, long loadedAtMillis) {}

    private final DSLContext dsl;
    private final long ttlMillis;
    private final ConcurrentHashMap<Long, Entry> cache = new ConcurrentHashMap<>();

    public GameClockRegistry(DSLContext dsl, long ttlMillis) {
        this.dsl = dsl;
        this.ttlMillis = ttlMillis;
    }

    public GameClock forSession(long sessionId) {
        long now = System.currentTimeMillis();
        Entry e = cache.get(sessionId);
        if (e != null && now - e.loadedAtMillis() < ttlMillis) return e.clock();
        GameClock clock = load(sessionId);
        cache.put(sessionId, new Entry(clock, now));
        return clock;
    }

    public void invalidate(long sessionId) {
        cache.remove(sessionId);
    }

    private GameClock load(long sessionId) {
        var r = dsl.select(GAME_SESSIONS.CLOCK_MODE, GAME_SESSIONS.GAME_START,
                           GAME_SESSIONS.CLOCK_REAL_START, GAME_SESSIONS.CLOCK_SPEED)
                .from(GAME_SESSIONS)
                .where(GAME_SESSIONS.ID.eq(sessionId))
                .fetchOne();
        if (r == null) throw new IllegalArgumentException("Unknown game session " + sessionId);
        return GameClocks.create(r.get(GAME_SESSIONS.CLOCK_MODE),
                Db.instant(r.get(GAME_SESSIONS.GAME_START)),
                Db.instant(r.get(GAME_SESSIONS.CLOCK_REAL_START)),
                r.get(GAME_SESSIONS.CLOCK_SPEED));
    }
}
