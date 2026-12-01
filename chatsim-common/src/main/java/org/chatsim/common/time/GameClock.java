package org.chatsim.common.time;

import java.time.Instant;

/**
 * Source of timestamps for every message/receipt. UTC is always recorded; game time is recorded
 * next to it when a game clock is configured. To connect a game-time server later, add an
 * implementation and a branch in {@link GameClocks#create}; the schema needs no change.
 */
public interface GameClock {

    default Instant utcNow() {
        return Instant.now();
    }

    /** In-game time, or {@code null} when no game clock is configured. */
    Instant gameNow();
}
