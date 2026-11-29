package ch.heigvd.dai.protocol;

import ch.heigvd.dai.bank.TileBank;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class ProtocolHandler {

    private final TileBank bank;

    public ProtocolHandler(TileBank bank) {
        this.bank = bank;
    }

    /**
     * Lit les commandes sur {@code in}, met a jour {@code bank} et ecrit les
     * reponses sur {@code out} jusqu'a la fermeture de la connexion (EOF).
     */
    public void handle(InputStream in, OutputStream out) throws IOException {
        // TODO: boucle de lecture des requetes, dispatch (LIST, UPLOAD, DOWNLOAD, REMOVE, MOSAIC) et ecriture des reponses
    }
}