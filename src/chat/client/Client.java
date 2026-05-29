package chat.client;

import chat.common.protocol.*;
import java.io.*;

/**
 * Cliente de chat. Thread principal lê stdin, virtual thread recebe mensagens.
 * Se existir uma sessão anterior (ficheiro .chat_session), tenta reconectar
 * automaticamente sem pedir login.
 */
public class Client {

    private final String host;
    private final int port;
    private ConnectionManager connection;
    private InputHandler inputHandler;
    private OutputHandler outputHandler;

    public Client(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public InputHandler getInputHandler() { return inputHandler; }

    public void start() {
        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║       Chat Client - CPD 2025/26      ║");
        System.out.println("╠══════════════════════════════════════╣");
        System.out.println("║  A ligar a " + host + ":" + port + "              ║");
        System.out.println("╚══════════════════════════════════════╝");

        connection = new ConnectionManager(host, port);

        try {
            // Tenta reconectar com sessão anterior (token guardado em ficheiro)
            if (connection.tryReconnectFromFile()) {
                // Reconexão bem-sucedida — já está autenticado
            } else {
                // Sem sessão anterior ou token expirado — autenticação normal
                connection.connect();
                System.out.println("Ligado ao servidor!\n");

                if (!authenticate()) {
                    System.out.println("Autenticação falhou.");
                    connection.close();
                    return;
                }
            }

            inputHandler = new InputHandler(connection);
            outputHandler = new OutputHandler(connection, this);
            Thread.startVirtualThread(outputHandler::run);
            
            // Requisitar a lista de salas após a autenticação bem-sucedida
            connection.send(Message.of(MessageType.ROOM_LIST));

            System.out.println("\nEscreva /help para ver os comandos.\n");
            BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in));
            System.out.print("> ");
            System.out.flush();

            String line;
            while ((line = stdin.readLine()) != null) {
                try {
                    if (!inputHandler.processInput(line)) break;
                } catch (IOException e) {
                    if (!connection.isConnected() && !connection.isReconnecting()) {
                        System.out.println("Conexão perdida. A aguardar reconexão...");
                    }
                }
                if (connection.isConnected()) {
                    String room = inputHandler.getActiveRoom();
                    System.out.print(room != null ? "[" + room + "] > " : "> ");
                    System.out.flush();
                }
            }

        } catch (IOException e) {
            System.err.println("Erro de conexão: " + e.getMessage());
        } finally {
            connection.close();
            System.out.println("\nDesconectado. Até breve!");
        }
    }

    private boolean authenticate() throws IOException {
        BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in));

        for (int attempts = 0; attempts < 5; attempts++) {
            System.out.println("1) Login");
            System.out.println("2) Registar");
            System.out.print("Escolha: ");
            System.out.flush();
            String choice = stdin.readLine();
            if (choice == null) return false;

            System.out.print("Username: ");
            System.out.flush();
            String username = stdin.readLine();
            if (username == null || username.isBlank()) continue;

            System.out.print("Password: ");
            System.out.flush();
            String password = stdin.readLine();
            if (password == null || password.isBlank()) continue;

            MessageType type = choice.trim().equals("2") ? MessageType.REGISTER : MessageType.LOGIN;
            connection.send(Message.of(type, username + ":" + password));

            Message response = connection.receive();
            if (response == null) {
                System.out.println("Servidor não respondeu.");
                return false;
            }

            if (response.type() == MessageType.AUTH_OK) {
                connection.setUsername(username);
                connection.setToken(response.content());
                System.out.println("Bem-vindo, " + username + "!");
                return true;
            } else {
                System.out.println("Erro: " + response.content() + "\n");
            }
        }
        return false;
    }

    public static void main(String[] args) {
        String host = "localhost";
        int port = 9090;

        for (int i = 0; i < args.length; i++) {
            if ("--host".equals(args[i]) && i + 1 < args.length) { host = args[++i]; }
            else if ("--port".equals(args[i]) && i + 1 < args.length) { port = Integer.parseInt(args[++i]); }
        }

        new Client(host, port).start();
    }
}
