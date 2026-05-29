package chat.server.auth;

import java.time.Instant;
import java.util.Set;

/**
 * Estado de sessão para reconexão por token.
 * Guarda o username, as salas em que o user estava, e o token atual.
 * Expira após 30 minutos de desconexão.
 */
public class SessionInfo {
    private final String username;
    private final Set<String> rooms;
    private final Instant createdAt;
    private String token;
    private int lastMessageIndex;

    public SessionInfo(String username, Set<String> rooms, String token) {
        this.username = username;
        this.rooms = rooms;
        this.createdAt = Instant.now();
        this.token = token;
        this.lastMessageIndex = 0;
    }

    public String getUsername() { return username; }
    public Set<String> getRooms() { return rooms; }
    public Instant getCreatedAt() { return createdAt; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public int getLastMessageIndex() { return lastMessageIndex; }
    public void setLastMessageIndex(int index) { this.lastMessageIndex = index; }

    public boolean isExpired() {
        return Instant.now().isAfter(createdAt.plusSeconds(30 * 60));
    }

    public void addRoom(String room) { rooms.add(room); }
    public void removeRoom(String room) { rooms.remove(room); }
}
