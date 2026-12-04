package org.chatsim.admin;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import org.chatsim.common.web.BootstrapListener;

/** Must be declared AFTER org.chatsim.common.web.BootstrapListener in web.xml. */
public class AdminBootstrapListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext ctx = event.getServletContext();
        ctx.setAttribute(AdminServices.ATTR, new AdminServices(
                BootstrapListener.dsl(ctx), BootstrapListener.clocks(ctx), BootstrapListener.config(ctx)));
    }
}
