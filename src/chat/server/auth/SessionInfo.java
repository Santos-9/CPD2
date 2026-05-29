package chat.server.auth;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Estado de sessão para reconexão por token.
 * Guarda o username, as salas em que o user estava, e o token atual.
 * Expira após 30 minutos de desconexão.
 */
public class SessionInfo {
    private final String username;
    private final Set<String> rooms;
    private Instant lastActivity;
    private String token;
    private final ReentrantLock roomsLock = new ReentrantLock();

    public SessionInfo(String username, Set<String> rooms, String token) {
        this(username, rooms, token, Instant.now());
    }

    public SessionInfo(String username, Set<String> rooms, String token, Instant lastActivity) {
        this.username = username;
        this.rooms = rooms;
        this.token = token;
        this.lastActivity = lastActivity;
    }

    public String getUsername() { return username; }

    public Set<String> getRooms() {
        roomsLock.lock();
        try {
            return Set.copyOf(rooms);
        } finally {
            roomsLock.unlock();
        }
    }

    public Instant getLastActivity() { return lastActivity; }
    public void updateActivity() { this.lastActivity = Instant.now(); }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public boolean isExpired() {
        return Instant.now().isAfter(lastActivity.plusSeconds(30 * 60));
    }

    public void addRoom(String room) {
        roomsLock.lock();
        try {
            rooms.add(room);
        } finally {
            roomsLock.unlock();
        }
    }

    public void removeRoom(String room) {
        roomsLock.lock();
        try {
            rooms.remove(room);
        } finally {
            roomsLock.unlock();
        }
    }

    /**
     * Serializa para: token|username|lastActivityMillis|room1,room2
     */
    public String serialize() {
        roomsLock.lock();
        try {
            return String.join("|",
                token,
                username,
                String.valueOf(lastActivity.toEpochMilli()),
                String.join(",", rooms)
            );
        } finally {
            roomsLock.unlock();
        }
    }

    public static SessionInfo deserialize(String line) {
        String[] parts = line.split("\\|", 4);
        if (parts.length < 3) return null;

        String token = parts[0];
        String username = parts[1];
        Instant lastActivity = Instant.ofEpochMilli(Long.parseLong(parts[2]));
        Set<String> rooms = new HashSet<>();
        if (parts.length > 3 && !parts[3].isBlank()) {
            for (String r : parts[3].split(",")) rooms.add(r);
        }

        return new SessionInfo(username, rooms, token, lastActivity);
    }
}
