package org.chatsim.common.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Configuration kept OUTSIDE the WAR files (credentials!), shared by the chat and admin apps.
 *
 * Lookup order for the file location:
 *   1. system property  -Dchatsim.config=/path/to/chatsim.properties
 *   2. environment var  CHATSIM_CONFIG
 *   3. /etc/chatsim/chatsim.properties
 */
public final class AppConfig {

    public static final String SYSPROP = "chatsim.config";
    public static final String ENVVAR = "CHATSIM_CONFIG";
    public static final String DEFAULT_PATH = "/etc/chatsim/chatsim.properties";

    private final Properties props;
    private final Path source;

    private AppConfig(Properties props, Path source) {
        this.props = props;
        this.source = source;
    }

    public static AppConfig load() throws IOException {
        String location = System.getProperty(SYSPROP);
        if (location == null || location.isBlank()) location = System.getenv(ENVVAR);
        if (location == null || location.isBlank()) location = DEFAULT_PATH;

        Path path = Path.of(location.trim());
        if (!Files.isReadable(path)) {
            throw new IOException("Config file not readable: " + path
                    + " (set -D" + SYSPROP + "=... or environment variable " + ENVVAR + ")");
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            p.load(r);
        }
        return new AppConfig(p, path);
    }

    public String get(String key, String defaultValue) {
        String v = props.getProperty(key);
        return (v == null || v.isBlank()) ? defaultValue : v.trim();
    }

    public String require(String key) {
        String v = get(key, null);
        if (v == null) throw new IllegalStateException("Missing config key '" + key + "' in " + source);
        return v;
    }

    public int getInt(String key, int defaultValue) {
        String v = get(key, null);
        return v == null ? defaultValue : Integer.parseInt(v);
    }

    public double getDouble(String key, double defaultValue) {
        String v = get(key, null);
        return v == null ? defaultValue : Double.parseDouble(v);
    }

    public Path source() {
        return source;
    }
}
