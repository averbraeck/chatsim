package org.chatsim.admin.util;

import java.text.Normalizer;
import java.util.Set;

public final class Slug {

    private Slug() {}

    /** "Anna de Vries" -> "anna.de.vries"; accents are dropped. Appends 2, 3, ... until the name is free. */
    public static String username(String displayName, Set<String> taken) {
        String base = Normalizer.normalize(displayName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", ".")
                .replaceAll("^\\.+|\\.+$", "");
        if (base.length() < 2) base = "user";
        if (base.length() > 40) base = base.substring(0, 40);
        String candidate = base;
        for (int i = 2; taken.contains(candidate.toLowerCase()); i++) candidate = base + i;
        return candidate;
    }
}
