package chat.server;

import chat.common.protocol.*;
import chat.server.auth.AuthManager;
import chat.server.auth.SessionInfo;
import chat.server.auth.TokenManager;
import chat.server.concurrency.MessageQueue;
import chat.server.room.Room;
import chat.server.room.RoomManager;

import java.io.*;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gere uma conexão de cliente.
 *
 * Duas virtual threads por cliente:
 * - Reader: lê mensagens do socket e processa comandos.
 * - Writer: drena a MessageQueue de saída e escreve no socket.
 *
 * A MessageQueue desacopla o broadcast do I/O — o broadcast nunca bloqueia.
 * Se o cliente for lento, a fila descarta mensagens antigas.
 */
public class ClientHandler {

    private final Socket socket;
    private final AuthManager authManager;
    private final TokenManager tokenManager;
    private final RoomManager roomManager;
    private final Server server;

    private BufferedReader reader;
    private BufferedWriter writer;
    private final MessageQueue<Message> outQueue = new MessageQueue<>(500);

    private volatile String username;
    private volatile boolean running = true;
    private Thread writerThread;
    private final ReentrantLock writerLock = new ReentrantLock();

    public ClientHandler(Socket socket, AuthManager authManager, TokenManager tokenManager,
                         RoomManager roomManager, Server server) {
        this.socket = socket;
        this.authManager = authManager;
        this.tokenManager = tokenManager;
        this.roomManager = roomManager;
        this.server = server;
    }

    public String getUsername() { return username; }

    public void enqueue(Message msg) {
        outQueue.enqueue(msg);
    }

    public void run() {
        try {
            reader = Protocol.reader(socket);
            writer = Protocol.writer(socket);
            writerThread = Thread.startVirtualThread(this::writerLoop);

            if (!handleAuth()) {
                shutdown();
                return;
            }

            handleMessages();

        } catch (IOException e) {
            System.out.println("[Server] Cliente desconectado: " +
                (username != null ? username : socket.getRemoteSocketAddress()) +
                " (" + e.getMessage() + ")");
        } finally {
            shutdown();
        }
    }

    private boolean handleAuth() throws IOException {
        while (running) {
            Message msg = Protocol.receive(reader);
            if (msg == null) return false;

            switch (msg.type()) {
                case LOGIN -> {
                    String[] parts = parseCredentials(msg.content());
                    if (parts == null) {
                        sendDirect(Message.authFail("Formato de credenciais inválido"));
                        continue;
                    }
                    if (authManager.authenticate(parts[0], parts[1])) {
                    this.username = parts[0];
                    if (server.isUserConnected(username)) {
                        // Encontrar o handler antigo e avisar? Por agora apenas desconecta o novo se já houver um
                        // Mas na reconexão (abaixo) nós substituímos.
                        sendDirect(Message.authFail("Utilizador já conectado"));
                        this.username = null;
                        continue;
                    }
                    String token = tokenManager.createToken(username);
                    server.registerClient(username, this);
                    sendDirect(Message.authOk(token));
                    System.out.println("[Server] Login: " + username);
                    return true;
                    } else {
                    sendDirect(Message.authFail("Username ou password inválidos"));
                    }
                    }
                    case REGISTER -> {
                    String[] parts = parseCredentials(msg.content());
                    if (parts == null) {
                    sendDirect(Message.authFail("Formato de credenciais inválido"));
                    continue;
                    }
                    if (authManager.register(parts[0], parts[1])) {
                    this.username = parts[0];
                    String token = tokenManager.createToken(username);
                    server.registerClient(username, this);
                    sendDirect(Message.authOk(token));
                    System.out.println("[Server] Registo: " + username);
                    return true;
                    } else {
                    sendDirect(Message.authFail("Username já existe"));
                    }
                    }
                    case RECONNECT -> {
                    String token = msg.content();
                    SessionInfo session = tokenManager.validateAndRotate(token);
                    if (session != null) {
                    this.username = session.getUsername();
                    // Importante: unregister o handler anterior se existir
                    // Mas aqui não temos a referência ao handler antigo facilmente sem expor o GuardedMap.
                    // O registerClient já substitui no mapa.
                    server.registerClient(username, this);
                    sendDirect(Message.authOk(session.getToken()));

                    for (String roomName : session.getRooms()) {
                        Room room = roomManager.getRoom(roomName);
                        if (room != null) {
                            room.join(username, this);
                            sendDirect(Message.of(MessageType.JOIN, username, roomName, "Reconectado"));
                        }
                    }

                    System.out.println("[Server] Reconexão: " + username);
                    return true;
                    } else {
                    sendDirect(Message.authFail("Token inválido ou expirado"));
                    }
                    }
                default -> sendDirect(Message.error("Faça LOGIN, REGISTER ou RECONNECT primeiro"));
            }
        }
        return false;
    }

    private void handleMessages() throws IOException {
        while (running) {
            Message msg = Protocol.receive(reader);
            if (msg == null) break;

            switch (msg.type()) {
                case JOIN -> handleJoin(msg);
                case LEAVE -> handleLeave(msg);
                case TEXT -> handleText(msg);
                case CREATE_ROOM -> handleCreateRoom(msg);
                case ROOM_LIST -> handleRoomList();
                case DISCONNECT -> { running = false; }
                case PING -> sendDirect(Message.of(MessageType.PONG));
                default -> sendDirect(Message.error("Comando desconhecido: " + msg.type()));
            }
        }
    }

    private void handleJoin(Message msg) {
        String roomName = msg.content();
        if (roomName == null || roomName.isBlank()) {
            enqueue(Message.error("Nome da sala necessário"));
            return;
        }

        Room room = roomManager.getRoom(roomName);
        if (room == null) {
            enqueue(Message.error("Sala '" + roomName + "' não existe"));
            return;
        }

        if (room.hasMember(username)) {
            enqueue(Message.error("Já está na sala '" + roomName + "'"));
            return;
        }

        room.join(username, this);
        tokenManager.addRoomToSession(username, roomName);
        room.broadcast(Message.of(MessageType.JOIN, username, roomName, username + " entrou na sala"));

        String members = String.join(",", room.getMemberNames());
        enqueue(new Message(MessageType.MEMBERS, null, roomName, members, System.currentTimeMillis()));

        System.out.println("[Server] " + username + " entrou na sala: " + roomName);
    }

    private void handleLeave(Message msg) {
        String roomName = msg.content();
        Room room = roomManager.getRoom(roomName);
        if (room == null || !room.hasMember(username)) {
            enqueue(Message.error("Não está na sala '" + roomName + "'"));
            return;
        }

        room.leave(username);
        tokenManager.removeRoomFromSession(username, roomName);
        room.broadcast(Message.of(MessageType.LEAVE, username, roomName, username + " saiu da sala"));
        System.out.println("[Server] " + username + " saiu da sala: " + roomName);
    }

    private void handleText(Message msg) {
        String roomName = msg.room();
        if (roomName == null || roomName.isBlank()) {
            enqueue(Message.error("Nome da sala necessário"));
            return;
        }

        Room room = roomManager.getRoom(roomName);
        if (room == null) {
            enqueue(Message.error("Sala '" + roomName + "' não existe"));
            return;
        }

        if (!room.hasMember(username)) {
            enqueue(Message.error("Não está na sala '" + roomName + "'"));
            return;
        }

        Message textMsg = Message.text(username, roomName, msg.content());
        room.broadcast(textMsg);
    }

    private void handleCreateRoom(Message msg) {
        String content = msg.content();
        if (content == null || content.isBlank()) {
            enqueue(Message.error("Nome da sala necessário"));
            return;
        }

        String[] parts = content.split("\\|", 3);
        String roomName = parts[0].trim();
        boolean isAI = parts.length > 1 && parts[1].trim().equalsIgnoreCase("ai");
        String prompt = (parts.length > 2) ? parts[2].trim() : null;

        Room room = roomManager.createRoom(roomName, isAI, prompt);
        if (room == null) {
            enqueue(Message.error("Sala '" + roomName + "' já existe"));
        } else {
            enqueue(Message.of(MessageType.CREATE_ROOM, null, roomName,
                "Sala '" + roomName + "' criada" + (isAI ? " (AI)" : "")));
            System.out.println("[Server] Sala criada: " + roomName + (isAI ? " (AI)" : "") +
                (prompt != null ? " [Prompt: " + prompt + "]" : "") + " por " + username);
        }
    }

    private void handleRoomList() {
        Set<String> rooms = roomManager.getRoomNames();
        StringBuilder sb = new StringBuilder();
        for (String name : rooms) {
            Room room = roomManager.getRoom(name);
            if (room != null) {
                if (sb.length() > 0) sb.append(",");
                sb.append(name);
                if (room.isAiRoom()) sb.append("[AI]");
            }
        }
        enqueue(new Message(MessageType.ROOM_LIST_RESPONSE, null, null, sb.toString(), System.currentTimeMillis()));
    }

    private void sendDirect(Message msg) {
        try {
            writerLock.lock();
            try {
                Protocol.send(writer, msg);
            } finally {
                writerLock.unlock();
            }
        } catch (IOException e) {
            System.err.println("[Server] Erro ao enviar para " + username + ": " + e.getMessage());
            running = false;
        }
    }

    private void writerLoop() {
        try {
            while (running) {
                Message msg = outQueue.dequeue();
                if (msg == null) break;
                writerLock.lock();
                try {
                    Protocol.send(writer, msg);
                } finally {
                    writerLock.unlock();
                }
            }
        } catch (Exception e) {
            if (running) {
                System.err.println("[Server] Erro no writer de " + username + ": " + e.getMessage());
            }
        }
    }

    private void shutdown() {
        running = false;
        outQueue.close();

        if (username != null) {
            for (String roomName : roomManager.getRoomNames()) {
                Room room = roomManager.getRoom(roomName);
                if (room != null && room.hasMember(username)) {
                    room.leave(username);
                    room.broadcast(Message.of(MessageType.LEAVE, username, roomName,
                        username + " desconectou-se"));
                }
            }
            server.unregisterClient(username, this);
        }

        try { socket.close(); } catch (IOException ignored) {}
    }

    private String[] parseCredentials(String content) {
        if (content == null) return null;
        int sep = content.indexOf(':');
        if (sep <= 0 || sep >= content.length() - 1) return null;
        return new String[]{ content.substring(0, sep), content.substring(sep + 1) };
    }
}
