package org.chatsim.common.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory brute-force brake: at most {@code max} failures per key within 5 minutes. */
public final class LoginThrottle {

    private static final long WINDOW_MILLIS = 5 * 60_000L;
    private final ConcurrentHashMap<String, Deque<Long>> failures = new ConcurrentHashMap<>();

    public boolean blocked(String key, int max) {
        Deque<Long> d = failures.get(key);
        if (d == null) return false;
        synchronized (d) {
            prune(d);
            return d.size() >= max;
        }
    }

    public void fail(String key) {
        Deque<Long> d = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (d) {
            prune(d);
            d.addLast(System.currentTimeMillis());
        }
    }

    public void clear(String key) {
        failures.remove(key);
    }

    private static void prune(Deque<Long> d) {
        long cutoff = System.currentTimeMillis() - WINDOW_MILLIS;
        while (!d.isEmpty() && d.peekFirst() < cutoff) d.pollFirst();
    }
}
