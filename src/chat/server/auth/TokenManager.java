package chat.server.auth;

import chat.server.concurrency.GuardedMap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gestão de tokens de sessão para reconexão.
 * Tokens são rodados a cada reconexão (o antigo é invalidado, um novo é emitido).
 * Sessões são persistidas em sesssions.dat.
 */
public class TokenManager {

    private static final String SESSIONS_FILE = "sessions.dat";
    private final GuardedMap<String, SessionInfo> tokenToSession = new GuardedMap<>();
    private final GuardedMap<String, String> usernameToToken = new GuardedMap<>();
    private final ReentrantLock rotateLock = new ReentrantLock();

    public TokenManager() {
        loadSessions();
    }

    public String createToken(String username) {
        rotateLock.lock();
        try {
            String oldToken = usernameToToken.get(username);
            if (oldToken != null) {
                tokenToSession.remove(oldToken);
            }

            String token = UUID.randomUUID().toString();
            SessionInfo session = new SessionInfo(username, new HashSet<>(), token);
            tokenToSession.put(token, session);
            usernameToToken.put(username, token);
            saveSessions();
            return token;
        } finally {
            rotateLock.unlock();
        }
    }

    public SessionInfo validateAndRotate(String oldToken) {
        rotateLock.lock();
        try {
            SessionInfo session = tokenToSession.remove(oldToken);
            if (session == null || session.isExpired()) return null;

            String newToken = UUID.randomUUID().toString();
            session.setToken(newToken);
            session.updateActivity();
            tokenToSession.put(newToken, session);
            usernameToToken.put(session.getUsername(), newToken);
            saveSessions();
            return session;
        } finally {
            rotateLock.unlock();
        }
    }

    public SessionInfo getSessionByUsername(String username) {
        String token = usernameToToken.get(username);
        if (token == null) return null;
        return tokenToSession.get(token);
    }

    public void addRoomToSession(String username, String room) {
        SessionInfo session = getSessionByUsername(username);
        if (session != null) {
            session.addRoom(room);
            saveSessions();
        }
    }

    public void removeRoomFromSession(String username, String room) {
        SessionInfo session = getSessionByUsername(username);
        if (session != null) {
            session.removeRoom(room);
            saveSessions();
        }
    }

    public void invalidate(String username) {
        rotateLock.lock();
        try {
            String token = usernameToToken.remove(username);
            if (token != null) tokenToSession.remove(token);
            saveSessions();
        } finally {
            rotateLock.unlock();
        }
    }

    private void loadSessions() {
        Path path = Paths.get(SESSIONS_FILE);
        if (!Files.exists(path)) return;
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String line : lines) {
                SessionInfo session = SessionInfo.deserialize(line);
                if (session != null && !session.isExpired()) {
                    tokenToSession.put(session.getToken(), session);
                    usernameToToken.put(session.getUsername(), session.getToken());
                }
            }
        } catch (IOException e) {
            System.err.println("[Server] Aviso: erro ao carregar sessões: " + e.getMessage());
        }
    }

    private void saveSessions() {
        try {
            StringBuilder sb = new StringBuilder();
            for (var entry : tokenToSession.entriesSnapshot()) {
                sb.append(entry.getValue().serialize()).append("\n");
            }
            Files.writeString(Paths.get(SESSIONS_FILE), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[Server] Aviso: erro ao guardar sessões: " + e.getMessage());
        }
    }
}
