package chat.client;

import chat.common.protocol.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Recebe mensagens do servidor e apresenta ao utilizador.
 * Corre numa virtual thread para que novas mensagens apareçam
 * imediatamente, mesmo que o utilizador não esteja a escrever.
 * Se a conexão cair, tenta reconectar automaticamente.
 */
public class OutputHandler {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private final ConnectionManager connection;
    private final Client client;

    public OutputHandler(ConnectionManager connection, Client client) {
        this.connection = connection;
        this.client = client;
    }

    public void run() {
        while (true) {
            try {
                while (connection.isConnected()) {
                    Message msg = connection.receive();
                    if (msg == null) {
                        handleDisconnect();
                        break;
                    }
                    displayMessage(msg);
                }
            } catch (Exception e) {
                handleDisconnect();
            }

            // Se chegou aqui, ou reconectou ou desistiu
            if (!connection.isConnected()) {
                System.out.println("\nConexão perdida definitivamente.");
                break;
            }
            // Se reconectou, continua o loop
        }
    }

    private void handleDisconnect() {
        if (!connection.isReconnecting() && connection.getToken() != null) {
            connection.reconnect();
        }
    }

    private void displayMessage(Message msg) {
        String time = formatTime(msg.timestamp());
        switch (msg.type()) {
            case TEXT -> {
                System.out.printf("\r[%s] [%s] %s: %s%n", time,
                    msg.room() != null ? msg.room() : "?",
                    msg.sender() != null ? msg.sender() : "?",
                    msg.content());
                printPrompt();
            }
            case JOIN -> { if (msg.content() != null) { System.out.printf("\r[%s] >> %s%n", time, msg.content()); printPrompt(); } }
            case LEAVE -> { if (msg.content() != null) { System.out.printf("\r[%s] << %s%n", time, msg.content()); printPrompt(); } }
            case AUTH_OK -> { connection.setToken(msg.content()); System.out.println("Autenticado!"); }
            case AUTH_FAIL -> System.out.println("Erro: " + msg.content());
            case ROOM_LIST_RESPONSE -> {
                System.out.println("\nSalas:");
                if (msg.content() != null && !msg.content().isBlank()) {
                    for (String r : msg.content().split(",")) System.out.println("  " + r);
                } else { System.out.println("  (nenhuma)"); }
                printPrompt();
            }
            case MEMBERS -> { System.out.println("Membros de '" + msg.room() + "': " + msg.content()); printPrompt(); }
            case CREATE_ROOM -> { System.out.println(msg.content()); printPrompt(); }
            case ERROR -> { System.out.println("Erro: " + msg.content()); printPrompt(); }
            case PONG -> {}
            default -> { System.out.println("[" + msg.type() + "] " + msg.content()); printPrompt(); }
        }
    }

    private void printPrompt() {
        String room = client.getInputHandler() != null ? client.getInputHandler().getActiveRoom() : null;
        System.out.print(room != null ? "[" + room + "] > " : "> ");
        System.out.flush();
    }

    private String formatTime(long ts) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(ts), ZoneId.systemDefault()).format(TIME_FMT);
    }
}
