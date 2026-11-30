package ch.heigvd.dai.network;

import ch.heigvd.dai.bank.TileBank;
import ch.heigvd.dai.protocol.ProtocolHandler;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.net.Socket;

public class ClientHandler implements Runnable {

    private final Socket socket;
    private final TileBank bank;

    public ClientHandler(Socket socket, TileBank bank) {
        this.socket = socket;
        this.bank = bank;
    }

    @Override
    public void run() {
        String clientAddr = socket.getRemoteSocketAddress().toString();
        System.out.println("[Server] Client connected: " + clientAddr);

        try (socket;
             BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
             BufferedOutputStream out = new BufferedOutputStream(socket.getOutputStream())) {

            ProtocolHandler handler = new ProtocolHandler(bank);
            handler.handle(in, out);

        } catch (IOException e) {
            System.err.println("[Server] Connection error with " + clientAddr + ": " + e.getMessage());
        } catch (RuntimeException e) {
            System.err.println("[Server] Unexpected error with " + clientAddr + ": " + e.getMessage());
        } finally {
            System.out.println("[Server] Client disconnected: " + clientAddr);
        }
    }
}