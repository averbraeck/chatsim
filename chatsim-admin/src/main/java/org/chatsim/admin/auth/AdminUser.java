package org.chatsim.admin.auth;

import java.io.Serializable;

public record AdminUser(long id, String username) implements Serializable {}
