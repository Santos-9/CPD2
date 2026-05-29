package chat.server;

import chat.server.auth.AuthManager;
import chat.server.auth.TokenManager;
import chat.server.concurrency.GuardedMap;
import chat.server.room.RoomManager;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * Servidor principal. Aceita conexões TCP e lança uma virtual thread
 * por cliente. Cada cliente tem duas virtual threads: reader + writer.
 */
public class Server {

    private final int port;
    private final AuthManager authManager = new AuthManager();
    private final TokenManager tokenManager = new TokenManager();
    private final RoomManager roomManager = new RoomManager();
    private final GuardedMap<String, ClientHandler> connectedClients = new GuardedMap<>();

    private volatile boolean running = true;

    public Server(int port) {
        this.port = port;
    }

    public void registerClient(String username, ClientHandler handler) {
        connectedClients.put(username, handler);
    }

    public void unregisterClient(String username, ClientHandler handler) {
        connectedClients.remove(username, handler);
    }

    public boolean isUserConnected(String username) {
        return connectedClients.containsKey(username);
    }

    public void start() {
        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║       Chat Server - CPD 2025/26      ║");
        System.out.println("║          Port: " + port + "                  ║");
        System.out.println("╚══════════════════════════════════════╝");
        System.out.println();
        System.out.println("[Server] Sala 'general' criada por defeito.");
        System.out.println("[Server] À espera de conexões...");

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (running) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("[Server] Nova conexão: " + clientSocket.getRemoteSocketAddress());

                Thread.startVirtualThread(() -> {
                    ClientHandler handler = new ClientHandler(
                        clientSocket, authManager, tokenManager, roomManager, this
                    );
                    handler.run();
                });
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[Server] Erro fatal: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    public void stop() {
        running = false;
    }

    public static void main(String[] args) {
        int port = 9090;

        for (int i = 0; i < args.length; i++) {
            if ("--port".equals(args[i]) && i + 1 < args.length) {
                port = Integer.parseInt(args[i + 1]);
                i++;
            }
        }

        Server server = new Server(port);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n[Server] A desligar...");
            server.stop();
        }));

        server.start();
    }
}
