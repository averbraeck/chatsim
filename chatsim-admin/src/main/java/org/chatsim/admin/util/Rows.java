package org.chatsim.admin.util;

import java.util.LinkedHashMap;
import java.util.Map;

/** The JSPs read plain maps (${row.name}), which works with every EL version and needs no bean classes. */
public final class Rows {

    private Rows() {}

    public static Map<String, Object> of(Object... keyValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) m.put((String) keyValues[i], keyValues[i + 1]);
        return m;
    }

    /** TINYINT(1) whichever Java type the generator produced. */
    public static boolean bool(Object v) {
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        return false;
    }
}
