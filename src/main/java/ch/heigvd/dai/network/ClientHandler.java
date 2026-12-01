package ch.heigvd.dai.network;

import ch.heigvd.dai.bank.TileBank;
import ch.heigvd.dai.protocol.ProtocolHandler;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.net.Socket;

/**
 * Sert un client connecte : branche son socket sur un {@link ProtocolHandler}
 * jusqu'a ce que le client ferme la connexion ou qu'une erreur survienne.
 *
 * <p>Le socket et ses flux sont toujours fermes a la fin, quelle qu'en soit la
 * cause. Une instance est executee par un thread virtuel par client.
 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final TileBank bank;

    /**
     * @param socket connexion acceptee par le serveur
     * @param bank banque partagee entre tous les clients
     */
    public ClientHandler(Socket socket, TileBank bank) {
        this.socket = socket;
        this.bank = bank;
    }

    @Override
    public void run() {
        String clientAddr = socket.getRemoteSocketAddress().toString();
        System.out.println("[Serveur] Client connecte : " + clientAddr);

        try (socket;
             BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
             BufferedOutputStream out = new BufferedOutputStream(socket.getOutputStream())) {

            ProtocolHandler handler = new ProtocolHandler(bank);
            handler.handle(in, out);

        } catch (IOException e) {
            System.err.println("[Serveur] Erreur de connexion avec " + clientAddr + " : " + e.getMessage());
        } catch (RuntimeException e) {
            System.err.println("[Serveur] Erreur inattendue avec " + clientAddr + " : " + e.getMessage());
        } finally {
            System.out.println("[Serveur] Client deconnecte : " + clientAddr);
        }
    }
}