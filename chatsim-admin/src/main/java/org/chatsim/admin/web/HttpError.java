package org.chatsim.admin.web;

/** Thrown by servlets; AdminServlet turns it into an error page with that status. */
final class HttpError extends RuntimeException {

    private final int status;

    HttpError(int status, String message) {
        super(message);
        this.status = status;
    }

    int status() {
        return status;
    }
}
