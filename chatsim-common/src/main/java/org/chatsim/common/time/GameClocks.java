package org.chatsim.common.time;

import java.time.Duration;
import java.time.Instant;

/** Builds a {@link GameClock} from the clock columns of a game_sessions row. */
public final class GameClocks {

    private GameClocks() {}

    /**
     * clock_mode 'none'   -> game_time stays NULL
     * clock_mode 'scaled' -> gameStart + (realNow - realStart) * speed
     * (later) 'http'      -> poll the game-time server; add a case here and the value to the ENUM.
     */
    public static GameClock create(String mode, Instant gameStart, Instant realStart, double speed) {
        switch (mode) {
            case "none":
                return new NoGameClock();
            case "scaled":
                if (gameStart == null || realStart == null) {
                    throw new IllegalArgumentException("scaled clock needs game_start and clock_real_start");
                }
                return new ScaledGameClock(gameStart, realStart, speed);
            default:
                throw new IllegalArgumentException("Unsupported clock_mode '" + mode + "'");
        }
    }

    private static final class NoGameClock implements GameClock {
        @Override
        public Instant gameNow() {
            return null;
        }
    }

    private static final class ScaledGameClock implements GameClock {
        private final Instant gameStart;
        private final Instant realStart;
        private final double speed;

        ScaledGameClock(Instant gameStart, Instant realStart, double speed) {
            this.gameStart = gameStart;
            this.realStart = realStart;
            this.speed = speed;
        }

        @Override
        public Instant gameNow() {
            long realNanos = Duration.between(realStart, Instant.now()).toNanos();
            return gameStart.plusNanos((long) (realNanos * speed));
        }
    }
}
