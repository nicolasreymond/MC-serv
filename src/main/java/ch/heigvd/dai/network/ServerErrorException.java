package ch.heigvd.dai.network;

import ch.heigvd.dai.protocol.ErrorCode;
import java.io.IOException;

/**
 * Le serveur a repondu "ERROR &lt;code&gt;" : la commande a ete comprise mais
 * refusee (nom deja pris, tuile introuvable, BMP invalide, ...). La connexion
 * reste utilisable pour les commandes suivantes.
 */
public class ServerErrorException extends IOException {

    private final ErrorCode errorCode;

    public ServerErrorException(ErrorCode errorCode) {
        super("Le serveur a repondu ERROR " + errorCode.code() + " (" + errorCode + ")");
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
