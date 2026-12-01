package org.chatsim.common.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.chatsim.common.config.AppConfig;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.conf.Settings;
import org.jooq.impl.DSL;

import javax.sql.DataSource;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** HikariCP factory plus UTC helpers. All DATETIME columns hold UTC. */
public final class Db {

    static {
        // jOOQ prints a banner and tips at first use; keep Tomcat's logs clean.
        System.setProperty("org.jooq.no-logo", "true");
        System.setProperty("org.jooq.no-tips", "true");
    }

    private Db() {}

    /**
     * One thread-safe DSLContext on top of the Hikari pool; each query borrows and returns a connection.
     * Inside {@code dsl.transaction(cfg -> ...)} a single connection is held for the whole transaction.
     */
    public static DSLContext createDsl(DataSource dataSource) {
        Settings settings = new Settings().withRenderSchema(false);
        return DSL.using(dataSource, SQLDialect.MARIADB, settings);
    }

    public static HikariDataSource createDataSource(AppConfig cfg, String poolName) {
        HikariConfig hc = new HikariConfig();
        hc.setPoolName(poolName);
        hc.setDriverClassName("org.mariadb.jdbc.Driver");
        hc.setJdbcUrl(cfg.require("db.url"));
        hc.setUsername(cfg.require("db.user"));
        hc.setPassword(cfg.require("db.password"));
        hc.setMaximumPoolSize(cfg.getInt("db.pool.max", 10));
        hc.setMinimumIdle(cfg.getInt("db.pool.minIdle", 2));
        // Makes CURRENT_TIMESTAMP / NOW() UTC as well, whatever the server's own time zone is.
        hc.setConnectionInitSql("SET time_zone = '+00:00'");
        return new HikariDataSource(hc);
    }

    /** Instant -> value for a DATETIME(3) column (no time-zone conversion by the driver). */
    public static LocalDateTime utc(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** jOOQ DATETIME(3) value (LocalDateTime, UTC) -> Instant (null-safe). */
    public static Instant instant(LocalDateTime utcValue) {
        return utcValue == null ? null : utcValue.toInstant(ZoneOffset.UTC);
    }

    /** DATETIME(3) column -> Instant (null-safe), for plain JDBC code. */
    public static Instant instant(ResultSet rs, String column) throws SQLException {
        LocalDateTime ldt = rs.getObject(column, LocalDateTime.class);
        return ldt == null ? null : ldt.toInstant(ZoneOffset.UTC);
    }
}
