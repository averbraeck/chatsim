package org.chatsim.admin.util;

import org.chatsim.common.db.Db;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** Date/time helpers: everything in the database and in the admin forms is UTC. */
public final class T {

    private static final DateTimeFormatter SHOW = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
    private static final DateTimeFormatter SHOW_MS = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSS");
    private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss");

    private T() {}

    public static LocalDateTime now() {
        return Db.utc(Instant.now());
    }

    public static String show(LocalDateTime t) {
        return t == null ? "" : SHOW.format(t);
    }

    public static String showMs(LocalDateTime t) {
        return t == null ? "" : SHOW_MS.format(t);
    }

    /** Value for an <input type="datetime-local" step="1">. */
    public static String input(LocalDateTime t) {
        return t == null ? "" : INPUT.format(t);
    }

    /** Accepts 2026-11-26T10:00[:00[.123]], "2026-11-26 10:00" and a trailing Z; blank -> null. */
    public static LocalDateTime parse(String s) {
        if (s == null || s.isBlank()) return null;
        String v = s.trim().replace(' ', 'T');
        if (v.endsWith("Z")) v = v.substring(0, v.length() - 1);
        try {
            return LocalDateTime.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Cannot read date/time '" + s + "' (use yyyy-MM-dd HH:mm[:ss], UTC)");
        }
    }
}
