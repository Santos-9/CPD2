package chat.server.room;

import chat.common.protocol.Message;
import chat.server.ClientHandler;
import chat.server.concurrency.GuardedList;
import chat.server.concurrency.GuardedMap;

import java.util.List;
import java.util.Set;

/**
 * Sala de chat. Thread-safe para acesso concorrente a membros e broadcast.
 *
 * O broadcast NÃO escreve diretamente nos sockets — coloca na MessageQueue
 * de cada cliente. Cada cliente tem a sua writer thread a drenar a fila.
 * Se um cliente for lento, a fila descarta mensagens antigas sem bloquear.
 */
public class Room {

    private final String name;
    private final boolean aiRoom;
    private final GuardedMap<String, ClientHandler> members = new GuardedMap<>();
    private final GuardedList<Message> history = new GuardedList<>();

    public Room(String name) {
        this(name, false);
    }

    protected Room(String name, boolean aiRoom) {
        this.name = name;
        this.aiRoom = aiRoom;
    }

    public String getName() { return name; }
    public boolean isAiRoom() { return aiRoom; }

    public void join(String username, ClientHandler handler) {
        members.put(username, handler);
    }

    public void leave(String username) {
        members.remove(username);
    }

    public boolean hasMember(String username) {
        return members.containsKey(username);
    }

    public Set<String> getMemberNames() {
        return members.keysSnapshot();
    }

    public void broadcast(Message msg) {
        history.add(msg);
        List<ClientHandler> snapshot = members.valuesSnapshot();
        for (ClientHandler handler : snapshot) {
            handler.enqueue(msg);
        }
    }

    public List<Message> getHistory() {
        return history.snapshot();
    }

    public List<Message> getHistoryFrom(int fromIndex) {
        return history.subListFrom(fromIndex);
    }

    public int getHistorySize() {
        return history.size();
    }
}
