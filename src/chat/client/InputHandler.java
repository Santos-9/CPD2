package chat.client;

import chat.common.protocol.*;

import java.io.IOException;

/**
 * Processa input do utilizador e traduz comandos em mensagens do protocolo.
 */
public class InputHandler {

    private final ConnectionManager connection;
    private volatile String activeRoom = null;

    public InputHandler(ConnectionManager connection) {
        this.connection = connection;
    }

    public String getActiveRoom() { return activeRoom; }
    public void setActiveRoom(String room) { this.activeRoom = room; }

    public boolean processInput(String line) throws IOException {
        if (line == null || line.isBlank()) return true;
        line = line.trim();

        if (line.startsWith("/")) {
            return handleCommand(line);
        } else {
            return handleText(line);
        }
    }

    private boolean handleCommand(String input) throws IOException {
        String[] parts = input.split("\\s+", 2);
        String cmd = parts[0].toLowerCase();
        String arg = parts.length > 1 ? parts[1].trim() : "";

        switch (cmd) {
            case "/join" -> {
                if (arg.isEmpty()) {
                    System.out.println("Uso: /join <sala>");
                    return true;
                }
                connection.send(Message.of(MessageType.JOIN, null, null, arg));
                activeRoom = arg;
                System.out.println("A entrar na sala '" + arg + "'...");
            }
            case "/leave" -> {
                String room = arg.isEmpty() ? activeRoom : arg;
                if (room == null) {
                    System.out.println("Uso: /leave <sala>");
                    return true;
                }
                connection.send(Message.of(MessageType.LEAVE, null, null, room));
                if (room.equals(activeRoom)) activeRoom = null;
                System.out.println("A sair da sala '" + room + "'...");
            }
            case "/create" -> {
                if (arg.isEmpty()) {
                    System.out.println("Uso: /create <sala> [ai] [prompt]");
                    return true;
                }
                String[] createParts = arg.split("\\s+");
                String roomName;
                String roomType = "";
                String prompt = "";

                int aiIndex = -1;
                for (int i = 0; i < createParts.length; i++) {
                    if (createParts[i].equalsIgnoreCase("ai")) {
                        aiIndex = i;
                        break;
                    }
                }

                if (aiIndex != -1) {
                    // Reconstruct room name from everything before "ai"
                    StringBuilder nameBuilder = new StringBuilder();
                    for (int i = 0; i < aiIndex; i++) {
                        if (i > 0) nameBuilder.append(" ");
                        nameBuilder.append(createParts[i]);
                    }
                    roomName = nameBuilder.toString().trim();
                    roomType = "|ai";

                    // Everything after "ai" is the prompt
                    StringBuilder promptBuilder = new StringBuilder();
                    for (int i = aiIndex + 1; i < createParts.length; i++) {
                        if (i > aiIndex + 1) promptBuilder.append(" ");
                        promptBuilder.append(createParts[i]);
                    }
                    if (promptBuilder.length() > 0) {
                        prompt = "|" + promptBuilder.toString();
                    }
                } else {
                    roomName = arg;
                }
                connection.send(Message.of(MessageType.CREATE_ROOM, null, null, roomName + roomType + prompt));
            }
            case "/rooms" -> {
                connection.send(Message.of(MessageType.ROOM_LIST));
            }
            case "/room" -> {
                if (arg.isEmpty()) {
                    if (activeRoom != null) {
                        System.out.println("Sala ativa: " + activeRoom);
                    } else {
                        System.out.println("Nenhuma sala ativa. Use /join <sala>");
                    }
                } else {
                    activeRoom = arg;
                    System.out.println("Sala ativa: " + activeRoom);
                }
            }
            case "/help" -> printHelp();
            case "/quit", "/exit" -> {
                connection.send(Message.of(MessageType.DISCONNECT));
                connection.deleteSession();
                return false;
            }
            default -> System.out.println("Comando desconhecido. Use /help.");
        }
        return true;
    }

    private boolean handleText(String text) throws IOException {
        if (activeRoom == null) {
            System.out.println("Nenhuma sala ativa. Use /join <sala> primeiro.");
            return true;
        }
        connection.send(new Message(MessageType.TEXT, null, activeRoom, text, System.currentTimeMillis()));
        return true;
    }

    private void printHelp() {
        System.out.println();
        System.out.println("╔══════════════════════════════════════════╗");
        System.out.println("║              Comandos Disponíveis         ║");
        System.out.println("╠══════════════════════════════════════════╣");
        System.out.println("║  /join <sala>       Entrar numa sala      ║");
        System.out.println("║  /leave [sala]      Sair de uma sala      ║");
        System.out.println("║  /create <n> [ai] [p] Criar sala          ║");
        System.out.println("║  /rooms             Listar salas          ║");
        System.out.println("║  /room [sala]       Ver/mudar sala ativa  ║");
        System.out.println("║  /help              Mostrar ajuda         ║");
        System.out.println("║  /quit              Desconectar           ║");
        System.out.println("║                                           ║");
        System.out.println("║  <texto>            Enviar mensagem       ║");
        System.out.println("╚══════════════════════════════════════════╝");
        System.out.println();
    }
}
