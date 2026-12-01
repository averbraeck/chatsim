package org.chatsim.chat.service;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import org.chatsim.common.web.BootstrapListener;

/** Must be declared AFTER org.chatsim.common.web.BootstrapListener in web.xml. */
public class ChatBootstrapListener implements ServletContextListener {

    private static final String ATTR_POLLER = "chatsim.poller";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext ctx = event.getServletContext();
        ChatServices services = new ChatServices(
                BootstrapListener.dsl(ctx), BootstrapListener.clocks(ctx), BootstrapListener.config(ctx));
        ctx.setAttribute(ChatServices.ATTR, services);

        ScriptedPoller poller = new ScriptedPoller(services.messages, services.chat);
        poller.start();
        ctx.setAttribute(ATTR_POLLER, poller);
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        Object p = event.getServletContext().getAttribute(ATTR_POLLER);
        if (p instanceof ScriptedPoller poller) poller.close();
    }
}
