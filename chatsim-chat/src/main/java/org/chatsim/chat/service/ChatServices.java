package org.chatsim.chat.service;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import org.chatsim.chat.repo.AuditRepository;
import org.chatsim.chat.repo.ConversationRepository;
import org.chatsim.chat.repo.MessageRepository;
import org.chatsim.chat.repo.UserRepository;
import org.chatsim.common.config.AppConfig;
import org.chatsim.common.security.LoginThrottle;
import org.chatsim.common.time.GameClockRegistry;
import org.jooq.DSLContext;

import java.net.URI;

/** The chat app's object graph, created once at startup and fetched from the ServletContext. */
public final class ChatServices {

    public static final String ATTR = "chatsim.chat";

    public final UserRepository users;
    public final ConversationRepository conversations;
    public final MessageRepository messages;
    public final AuditRepository audit;
    public final ChatHub hub = new ChatHub();
    public final ChatService chat;
    public final LoginThrottle throttle = new LoginThrottle();
    public final int maxImageBytes;
    public final int maxAvatarBytes;
    /** host[:port] of chat.publicUrl; WebSocket handshakes from this origin are accepted (besides the Host header). */
    public final String allowedOriginAuthority;
    /** UI settings (chat.* in the config file) handed to the JSPs; assetVersion busts browser caches per deployment. */
    public final String appName;
    public final String theme;        // whatsapp | signal
    public final String locale;       // en | nl | ...  (texts live in static/js/i18n.js)
    public final String timeDisplay;  // local | game
    public final String assetVersion;

    public ChatServices(DSLContext dsl, GameClockRegistry clocks, AppConfig cfg) {
        this.users = new UserRepository(dsl);
        this.conversations = new ConversationRepository(dsl);
        this.messages = new MessageRepository(dsl);
        this.audit = new AuditRepository(dsl);
        this.chat = new ChatService(conversations, messages, clocks, hub);
        this.maxImageBytes = cfg.getInt("chat.maxImageBytes", 8_000_000);
        this.maxAvatarBytes = cfg.getInt("chat.maxAvatarBytes", 1_000_000);
        String authority = null;
        try {
            authority = URI.create(cfg.get("chat.publicUrl", "")).getAuthority();
        } catch (IllegalArgumentException ignored) {
            // no usable public URL configured
        }
        this.allowedOriginAuthority = authority;
        this.appName = cfg.get("chat.appName", "Chat");
        this.theme = "signal".equalsIgnoreCase(cfg.get("chat.theme", "whatsapp")) ? "signal" : "whatsapp";
        String loc = cfg.get("chat.locale", "en");
        this.locale = loc.matches("[a-z]{2}(-[A-Z]{2})?") ? loc : "en";
        this.timeDisplay = "game".equalsIgnoreCase(cfg.get("chat.timeDisplay", "local")) ? "game" : "local";
        this.assetVersion = Long.toString(System.currentTimeMillis(), 36);
    }

    /** Makes appName, theme, locale, timeDisplay and v (asset version) available to the JSP being rendered. */
    public void decorate(HttpServletRequest req) {
        req.setAttribute("appName", appName);
        req.setAttribute("theme", theme);
        req.setAttribute("locale", locale);
        req.setAttribute("timeDisplay", timeDisplay);
        req.setAttribute("v", assetVersion);
    }

    public static ChatServices get(ServletContext ctx) {
        return (ChatServices) ctx.getAttribute(ATTR);
    }
}
