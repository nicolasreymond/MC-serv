package ch.heigvd.dai.network;

import ch.heigvd.dai.bank.TileBank;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TileServer {

    public static final int DEFAULT_PORT = 7000;

    private final int port;
    private final TileBank bank;
    private volatile boolean running = false;
    private ServerSocket serverSocket;

    public TileServer(int port, TileBank bank) {
        this.port = port;
        this.bank = bank;
    }

    public void start() {
        running = true;

        try (ServerSocket server = new ServerSocket(port);
             ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            this.serverSocket = server;
            System.out.println("[Server] Listening on port " + port);

            while (running) {
                try {
                    Socket clientSocket = server.accept();
                    executor.submit(new ClientHandler(clientSocket, bank));
                } catch (SocketException e) {
                    // Déclenché volontairement quand stop() ferme le ServerSocket
                    if (running) {
                        System.err.println("[Server] Socket error while accepting client: " + e.getMessage());
                    }
                } catch (IOException e) {
                    System.err.println("[Server] I/O error while accepting client: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.err.println("[Server] Could not start server on port " + port + ": " + e.getMessage());
        } finally {
            running = false;
            System.out.println("[Server] Stopped.");
        }
    }

    public void stop() {
        running = false;
        ServerSocket server = this.serverSocket;
        if (server != null && !server.isClosed()) {
            try {
                server.close();
            } catch (IOException e) {
                System.err.println("[Server] Error while closing server socket: " + e.getMessage());
            }
        }
    }
}