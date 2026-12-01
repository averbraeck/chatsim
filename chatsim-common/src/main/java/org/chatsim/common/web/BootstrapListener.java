package org.chatsim.common.web;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import org.chatsim.common.config.AppConfig;
import org.chatsim.common.db.Db;
import org.chatsim.common.time.GameClockRegistry;
import org.jooq.DSLContext;

import javax.sql.DataSource;

/**
 * Registered in web.xml of both WARs. Fails the deployment (fail fast) if the config is missing
 * or the database is unreachable; check catalina.out / localhost.<date>.log in that case.
 */
public class BootstrapListener implements ServletContextListener {

    private static final String ATTR_CONFIG = "chatsim.config";
    private static final String ATTR_DS = "chatsim.dataSource";
    private static final String ATTR_DSL = "chatsim.dsl";
    private static final String ATTR_CLOCKS = "chatsim.clocks";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext ctx = event.getServletContext();
        try {
            AppConfig cfg = AppConfig.load();
            HikariDataSource ds = Db.createDataSource(cfg, ctx.getServletContextName());
            ctx.setAttribute(ATTR_CONFIG, cfg);
            DSLContext dsl = Db.createDsl(ds);
            ctx.setAttribute(ATTR_DS, ds);
            ctx.setAttribute(ATTR_DSL, dsl);
            ctx.setAttribute(ATTR_CLOCKS, new GameClockRegistry(dsl, cfg.getInt("clock.cacheSeconds", 15) * 1000L));
            ctx.log("ChatSim started; config=" + cfg.source());
        } catch (Exception e) {
            ctx.log("ChatSim startup FAILED: " + e.getMessage(), e);
            throw new IllegalStateException("ChatSim startup failed: " + e.getMessage(), e);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        Object ds = event.getServletContext().getAttribute(ATTR_DS);
        if (ds instanceof HikariDataSource hikari) hikari.close();
    }

    public static AppConfig config(ServletContext ctx) {
        return (AppConfig) ctx.getAttribute(ATTR_CONFIG);
    }

    public static DataSource dataSource(ServletContext ctx) {
        return (DataSource) ctx.getAttribute(ATTR_DS);
    }

    public static DSLContext dsl(ServletContext ctx) {
        return (DSLContext) ctx.getAttribute(ATTR_DSL);
    }

    public static GameClockRegistry clocks(ServletContext ctx) {
        return (GameClockRegistry) ctx.getAttribute(ATTR_CLOCKS);
    }
}
