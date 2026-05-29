package chat.server.auth;

import chat.server.concurrency.GuardedMap;

import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gestão de tokens de sessão para reconexão.
 * Tokens são rodados a cada reconexão (o antigo é invalidado, um novo é emitido).
 */
public class TokenManager {

    private final GuardedMap<String, SessionInfo> tokenToSession = new GuardedMap<>();
    private final GuardedMap<String, String> usernameToToken = new GuardedMap<>();
    private final ReentrantLock rotateLock = new ReentrantLock();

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
            tokenToSession.put(newToken, session);
            usernameToToken.put(session.getUsername(), newToken);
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
        if (session != null) session.addRoom(room);
    }

    public void removeRoomFromSession(String username, String room) {
        SessionInfo session = getSessionByUsername(username);
        if (session != null) session.removeRoom(room);
    }

    public void invalidate(String username) {
        rotateLock.lock();
        try {
            String token = usernameToToken.remove(username);
            if (token != null) tokenToSession.remove(token);
        } finally {
            rotateLock.unlock();
        }
    }
}
