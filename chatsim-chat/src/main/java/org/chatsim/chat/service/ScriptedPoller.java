package org.chatsim.chat.service;

import org.chatsim.chat.repo.MessageRepository;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The admin app is a separate web application, so it cannot reach our WebSocket hub. Messages it inserts
 * (messages.is_scripted = 1) are therefore picked up here every two seconds and pushed live to everybody
 * who is online in that conversation. Only messages inserted AFTER startup are pushed; older ones are
 * simply history.
 */
public final class ScriptedPoller implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ScriptedPoller.class.getName());

    private final MessageRepository messages;
    private final ChatService chat;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "chatsim-scripted-poller");
        t.setDaemon(true);
        return t;
    });
    private volatile long cursor;

    public ScriptedPoller(MessageRepository messages, ChatService chat) {
        this.messages = messages;
        this.chat = chat;
    }

    public void start() {
        cursor = messages.maxId();
        executor.scheduleWithFixedDelay(this::poll, 2, 2, TimeUnit.SECONDS);
    }

    private void poll() {
        try {
            MessageRepository.Scan scan = messages.scanAfter(cursor);
            for (long id : scan.scriptedIds()) chat.pushScripted(id);
            cursor = scan.cursor();
        } catch (Throwable t) {                 // never let the scheduler die
            LOG.log(Level.WARNING, "scripted message poll failed", t);
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
