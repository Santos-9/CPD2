package chat.server.auth;

import chat.server.concurrency.GuardedMap;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

/**
 * Gestão de registo e autenticação de utilizadores.
 * Passwords guardadas com SHA-256 + salt. Thread-safe via GuardedMap.
 * Os dados de registo são persistidos num ficheiro (users.dat).
 */
public class AuthManager {

    private static final String USERS_FILE = "users.dat";
    private static final String SEPARATOR = "|";

    private final GuardedMap<String, User> users = new GuardedMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthManager() {
        loadUsers();
    }

    public boolean register(String username, String password) {
        if (users.containsKey(username)) return false;

        String salt = generateSalt();
        String hash = hashPassword(password, salt);
        User user = new User(username, hash, salt);
        User existing = users.computeIfAbsent(username, k -> user);

        if (existing == user) {
            saveUsers();
            return true;
        }
        return false;
    }

    public boolean authenticate(String username, String password) {
        User user = users.get(username);
        if (user == null) return false;
        String hash = hashPassword(password, user.getSalt());
        return hash.equals(user.getPasswordHash());
    }

    public boolean userExists(String username) {
        return users.containsKey(username);
    }

    private String generateSalt() {
        byte[] salt = new byte[16];
        secureRandom.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    private String hashPassword(String password, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes(StandardCharsets.UTF_8));
            byte[] hash = md.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    /**
     * Carrega utilizadores do ficheiro users.dat.
     * Formato: username|passwordHash|salt (um por linha).
     */
    private void loadUsers() {
        Path path = Paths.get(USERS_FILE);
        if (!Files.exists(path)) return;

        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String line : lines) {
                if (line.isBlank()) continue;
                String[] parts = line.split("\\|", 3);
                if (parts.length == 3) {
                    User user = new User(parts[0], parts[1], parts[2]);
                    users.put(parts[0], user);
                }
            }
            System.out.println("[Server] " + users.size() + " utilizadores carregados de " + USERS_FILE);
        } catch (IOException e) {
            System.err.println("[Server] Aviso: não foi possível carregar utilizadores: " + e.getMessage());
        }
    }

    /**
     * Guarda todos os utilizadores no ficheiro users.dat.
     */
    private void saveUsers() {
        try {
            StringBuilder sb = new StringBuilder();
            for (var entry : users.entriesSnapshot()) {
                User u = entry.getValue();
                sb.append(u.getUsername()).append(SEPARATOR)
                  .append(u.getPasswordHash()).append(SEPARATOR)
                  .append(u.getSalt()).append("\n");
            }
            Files.writeString(Paths.get(USERS_FILE), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[Server] Aviso: não foi possível guardar utilizadores: " + e.getMessage());
        }
    }
}
