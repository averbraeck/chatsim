package org.chatsim.chat.service;

/** A client error with an HTTP-style status code; shown to the user as {"error": message}. */
public class ChatException extends RuntimeException {

    private final int status;

    public ChatException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
