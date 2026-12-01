package org.chatsim.chat.util;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Formatting helpers. Timestamps leave the server as fixed-width UTC ISO strings (sortable, JS-parsable). */
public final class Fmt {

    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'");

    private Fmt() {}

    /** DATETIME(3) value (already UTC) -> "2026-11-25T21:55:00.123Z". */
    public static String iso(LocalDateTime utc) {
        return utc == null ? null : ISO.format(utc);
    }

    public static Long epochMillis(LocalDateTime utc) {
        return utc == null ? null : utc.toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    public static Integer intOrNull(Number n) {
        return n == null ? null : n.intValue();
    }

    /** Reads a TINYINT(1)/Boolean value whichever Java type the generator produced. */
    public static boolean bool(Object v) {
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        return false;
    }

    public static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
