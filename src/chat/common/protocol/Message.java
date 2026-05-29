package chat.common.protocol;

import java.time.Instant;
import java.util.Objects;

public record Message(
    MessageType type,
    String sender,
    String room,
    String content,
    long timestamp
) {
    public Message {
        Objects.requireNonNull(type, "Message type cannot be null");
    }

    public static Message of(MessageType type) {
        return new Message(type, null, null, null, Instant.now().toEpochMilli());
    }

    public static Message of(MessageType type, String content) {
        return new Message(type, null, null, content, Instant.now().toEpochMilli());
    }

    public static Message of(MessageType type, String sender, String room, String content) {
        return new Message(type, sender, room, content, Instant.now().toEpochMilli());
    }

    public static Message text(String sender, String room, String content) {
        return new Message(MessageType.TEXT, sender, room, content, Instant.now().toEpochMilli());
    }

    public static Message error(String reason) {
        return new Message(MessageType.ERROR, null, null, reason, Instant.now().toEpochMilli());
    }

    public static Message authOk(String token) {
        return new Message(MessageType.AUTH_OK, null, null, token, Instant.now().toEpochMilli());
    }

    public static Message authFail(String reason) {
        return new Message(MessageType.AUTH_FAIL, null, null, reason, Instant.now().toEpochMilli());
    }
}
