package chat.common.protocol;

public enum MessageType {
    LOGIN,
    REGISTER,
    AUTH_OK,
    AUTH_FAIL,
    RECONNECT,

    JOIN,
    LEAVE,
    CREATE_ROOM,
    ROOM_LIST,
    ROOM_LIST_RESPONSE,
    MEMBERS,

    TEXT,
    HISTORY,

    ERROR,
    PING,
    PONG,
    DISCONNECT
}
