package ch.heigvd.dai.network;

import ch.heigvd.dai.bank.TileBank;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TileServer {

    public static final int DEFAULT_PORT = 7000;

    private final int port;
    private final TileBank bank;
    private final Set<Socket> activeClients = ConcurrentHashMap.newKeySet();
    private volatile boolean running = false;
    private volatile ServerSocket serverSocket;

    public TileServer(int port, TileBank bank) {
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Port must be between 1 and 65535: " + port);
        this.port = port;
        this.bank = bank;
    }

    /**
     * Demarre la boucle d'ecoute TCP (bloquant jusqu'a {@link #stop()}).
     *
     * @return {@code true} si le serveur a demarre et s'est arrete proprement,
     *     {@code false} si l'ouverture du port a echoue
     */
    public boolean start() {
        running = true;

        try (ServerSocket server = new ServerSocket(port);
             ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            this.serverSocket = server;
            System.out.println("[Server] Listening on port " + port);

            while (running) {
                try {
                    Socket clientSocket = server.accept();
                    activeClients.add(clientSocket);
                    executor.submit(() -> {
                                            try { new ClientHandler(clientSocket, bank).run(); }
                                            finally { activeClients.remove(clientSocket); }
                                        });
                } catch (SocketException e) {
                    // Declenche volontairement quand stop() ferme le ServerSocket
                    if (running) System.err.println("[Server] Socket error while accepting client: " + e.getMessage());
                } catch (IOException e) {
                    System.err.println("[Server] I/O error while accepting client: " + e.getMessage());
                }
            }
            return true;
        } catch (IOException e) {
            System.err.println("[Server] Could not start server on port " + port + ": " + e.getMessage());
            return false;
        } finally {
            running = false;
            this.serverSocket = null;
            System.out.println("[Server] Stopped.");
        }
    }

    public void stop() {
        running = false;
        ServerSocket server = this.serverSocket;
        if (server != null && !server.isClosed()) {
            try { server.close(); }
            catch (IOException e) {
                System.err.println("[Server] Error while closing server socket: " + e.getMessage());
            }
        }
        for (Socket client : activeClients) {
            try { client.close(); }
            catch (IOException ignored) { /* Deja ferme ou en cours de fermeture */ }
        }
    }
}