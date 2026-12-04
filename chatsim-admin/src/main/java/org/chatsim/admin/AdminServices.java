package org.chatsim.admin;

import jakarta.servlet.ServletContext;
import org.chatsim.admin.repo.AccountRepo;
import org.chatsim.admin.repo.ChatRepo;
import org.chatsim.admin.repo.MessageRepo;
import org.chatsim.admin.repo.SessionRepo;
import org.chatsim.admin.repo.UserRepo;
import org.chatsim.common.config.AppConfig;
import org.chatsim.common.security.LoginThrottle;
import org.chatsim.common.time.GameClockRegistry;
import org.jooq.DSLContext;

/** The admin app's object graph, created once at startup (see AdminBootstrapListener). */
public final class AdminServices {

    public static final String ATTR = "chatsim.admin";

    public final DSLContext dsl;
    public final GameClockRegistry clocks;
    public final AccountRepo accounts;
    public final SessionRepo sessions;
    public final UserRepo users;
    public final ChatRepo chats;
    public final MessageRepo messages;
    public final LoginThrottle throttle = new LoginThrottle();
    /** chat.publicUrl without trailing slash: QR codes point to {chatPublicUrl}/qr?t=TOKEN. */
    public final String chatPublicUrl;
    public final String appName;
    /** Optional admin.setupKey: required on the first-run setup page when set. */
    public final String setupKey;
    public final String assetVersion = Long.toString(System.currentTimeMillis(), 36);

    public AdminServices(DSLContext dsl, GameClockRegistry clocks, AppConfig cfg) {
        this.dsl = dsl;
        this.clocks = clocks;
        this.accounts = new AccountRepo(dsl);
        this.sessions = new SessionRepo(dsl);
        this.users = new UserRepo(dsl);
        this.chats = new ChatRepo(dsl);
        this.messages = new MessageRepo(dsl, chats);
        String url = cfg.get("chat.publicUrl", "");
        this.chatPublicUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        this.appName = cfg.get("chat.appName", "Chat");
        this.setupKey = cfg.get("admin.setupKey", "");
    }

    public static AdminServices get(ServletContext ctx) {
        return (AdminServices) ctx.getAttribute(ATTR);
    }
}
