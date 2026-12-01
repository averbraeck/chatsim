package org.chatsim.chat.service;

/** A validated image ready to be stored as a BLOB. width/height may be null (unknown). */
public record ImageData(String mime, String fileName, byte[] data, Integer width, Integer height) {}
