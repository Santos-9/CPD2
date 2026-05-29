package chat.server.room;

import chat.server.concurrency.GuardedMap;

import java.util.Set;

/**
 * Gestão de todas as salas de chat. Thread-safe via GuardedMap.
 */
public class RoomManager {

    private final GuardedMap<String, Room> rooms = new GuardedMap<>();

    public RoomManager() {
        rooms.put("general", new Room("general"));
    }

    public Room getRoom(String name) {
        return rooms.get(name);
    }

    public Room createRoom(String name, boolean isAI) {
        return createRoom(name, isAI, null);
    }

    public Room createRoom(String name, boolean isAI, String prompt) {
        Room newRoom = isAI ? new AIRoom(name, prompt) : new Room(name);
        Room existing = rooms.computeIfAbsent(name, k -> newRoom);
        return existing == newRoom ? newRoom : null;
    }

    public Set<String> getRoomNames() {
        return rooms.keysSnapshot();
    }

    public boolean roomExists(String name) {
        return rooms.containsKey(name);
    }
}
