package chat.client;

import chat.common.protocol.*;

import java.io.*;
import java.net.Socket;
import java.nio.file.*;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gestão da conexão TCP ao servidor, incluindo reconexão automática.
 * O token é persistido num ficheiro (.chat_session) para sobreviver a
 * restarts do cliente. Na desconexão, tenta reconectar usando o token
 * guardado (sem guardar password).
 */
public class ConnectionManager {

    private final String host;
    private final int port;
    private volatile String token;
    private volatile String username;
    private volatile Socket socket;
    private volatile BufferedReader reader;
    private volatile BufferedWriter writer;
    private volatile boolean connected = false;
    private volatile boolean reconnecting = false;

    private final ReentrantLock sendLock = new ReentrantLock();
    private final ReentrantLock reconnectLock = new ReentrantLock();

    private static final int MAX_RECONNECT_ATTEMPTS = 10;
    private static final int RECONNECT_DELAY_MS = 2000;
    private static final Path SESSION_FILE = Paths.get(System.getProperty("user.home"), ".chat_session");

    public ConnectionManager(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public boolean connect() throws IOException {
        socket = new Socket(host, port);
        reader = Protocol.reader(socket);
        writer = Protocol.writer(socket);
        connected = true;
        return true;
    }

    /**
     * Tenta reconectar usando o token guardado em ficheiro.
     * Chamado ao arrancar o cliente, se existir sessão anterior.
     */
    public boolean tryReconnectFromFile() {
        String[] session = loadSession();
        if (session == null) return false;

        this.token = session[0];
        this.username = session[1];

        System.out.println("Sessão anterior encontrada (" + username + "). A tentar reconectar...");

        try {
            connect();
            Protocol.send(writer, Message.of(MessageType.RECONNECT, token));
            Message response = Protocol.receive(reader);

            if (response != null && response.type() == MessageType.AUTH_OK) {
                this.token = response.content();
                saveSession();
                System.out.println("Reconectado como " + username + "!");
                return true;
            } else {
                System.out.println("Sessão expirada. Necessário novo login.\n");
                deleteSession();
                close();
                return false;
            }
        } catch (IOException e) {
            System.out.println("Não foi possível reconectar: " + e.getMessage() + "\n");
            close();
            return false;
        }
    }

    /**
     * Reconexão automática após queda de conexão (cliente fica vivo).
     */
    public boolean reconnect() {
        reconnectLock.lock();
        try {
            if (reconnecting) return false;
            reconnecting = true;
            connected = false;

            System.out.println("\n[Conexão perdida] A tentar reconectar...");

            try {
                try { if (socket != null) socket.close(); } catch (IOException ignored) {}

                for (int attempt = 1; attempt <= MAX_RECONNECT_ATTEMPTS; attempt++) {
                    try {
                        Thread.sleep(RECONNECT_DELAY_MS * attempt);
                        System.out.println("  Tentativa " + attempt + "/" + MAX_RECONNECT_ATTEMPTS + "...");

                        socket = new Socket(host, port);
                        reader = Protocol.reader(socket);
                        writer = Protocol.writer(socket);

                        if (token != null) {
                            Protocol.send(writer, Message.of(MessageType.RECONNECT, token));
                            Message response = Protocol.receive(reader);

                            if (response != null && response.type() == MessageType.AUTH_OK) {
                                this.token = response.content();
                                connected = true;
                                saveSession();
                                System.out.println("  Reconectado com sucesso!");
                                return true;
                            } else {
                                System.out.println("  Token rejeitado pelo servidor.");
                                try { socket.close(); } catch (IOException ignored) {}
                                return false;
                            }
                        } else {
                            System.out.println("  Sem token — necessário novo login.");
                            return false;
                        }

                    } catch (Exception e) {
                        System.out.println("  Falhou: " + e.getMessage());
                    }
                }

                System.out.println("Não foi possível reconectar após " + MAX_RECONNECT_ATTEMPTS + " tentativas.");
                return false;
            } finally {
                reconnecting = false;
            }
        } finally {
            reconnectLock.unlock();
        }
    }

    // Persistência do token em ficheiro
    private void saveSession() {
        try {
            Files.writeString(SESSION_FILE, token + "\n" + username + "\n");
        } catch (IOException e) {
            System.err.println("Aviso: não foi possível guardar sessão: " + e.getMessage());
        }
    }

    public void deleteSession() {
        try { Files.deleteIfExists(SESSION_FILE); } catch (IOException ignored) {}
    }

    private String[] loadSession() {
        try {
            if (!Files.exists(SESSION_FILE)) return null;
            var lines = Files.readAllLines(SESSION_FILE);
            if (lines.size() >= 2 && !lines.get(0).isBlank() && !lines.get(1).isBlank()) {
                return new String[]{ lines.get(0).trim(), lines.get(1).trim() };
            }
        } catch (IOException ignored) {}
        return null;
    }

    public void setToken(String token) {
        this.token = token;
        saveSession();
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getToken() { return token; }
    public String getUsername() { return username; }
    public BufferedReader getReader() { return reader; }
    public BufferedWriter getWriter() { return writer; }
    public boolean isConnected() { return connected; }
    public boolean isReconnecting() { return reconnecting; }

    public void send(Message msg) throws IOException {
        if (reconnecting) return;
        sendLock.lock();
        try {
            Protocol.send(writer, msg);
        } finally {
            sendLock.unlock();
        }
    }

    public Message receive() throws IOException {
        return Protocol.receive(reader);
    }

    public void close() {
        connected = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {}
    }

    /**
     * Disconnect limpo: apaga o ficheiro de sessão.
     */
    public void gracefulDisconnect() {
        deleteSession();
        close();
    }
}
