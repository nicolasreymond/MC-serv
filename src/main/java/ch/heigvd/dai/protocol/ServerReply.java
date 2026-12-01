package ch.heigvd.dai.protocol;

/**
 * La premiere ligne d'une reponse du serveur, deja decoupee en statut +
 * arguments. Ne couvre que cette premiere ligne : les lignes de donnees qui
 * peuvent suivre (listing de LIST, payload binaire de DOWNLOAD/MOSAIC) sont
 * lues et interpretees separement par l'appelant. Construite a partir d'une
 * simple chaine, donc testable sans socket (voir docs/protocol.md section 3).
 */
public record ServerReply(Status status, ErrorCode errorCode, String[] args) {

    /** Issue d'une reponse : succes, erreur applicative, ou ligne illisible. */
    public enum Status {
        OK,
        ERROR,
        /** Ligne qui n'est ni "OK ..." ni "ERROR &lt;code&gt;" valide. */
        MALFORMED
    }

    /**
     * Parse une ligne recue du serveur (sans le '\n' final). Jamais
     * d'exception : une ligne illisible donne {@link Status#MALFORMED}.
     */
    public static ServerReply parse(String line) {
        if (line == null || line.isBlank()) {
            return new ServerReply(Status.MALFORMED, null, new String[0]);
        }

        String[] parts = line.trim().split("\\s+");
        String[] rest = java.util.Arrays.copyOfRange(parts, 1, parts.length);

        if (parts[0].equals("OK")) {
            return new ServerReply(Status.OK, null, rest);
        }

        if (parts[0].equals("ERROR")) {
            if (rest.length != 1) {
                return new ServerReply(Status.MALFORMED, null, new String[0]);
            }
            try {
                int code = Integer.parseInt(rest[0]);
                ErrorCode errorCode = ErrorCode.fromCode(code);
                if (errorCode == null) {
                    return new ServerReply(Status.MALFORMED, null, new String[0]);
                }
                return new ServerReply(Status.ERROR, errorCode, rest);
            } catch (NumberFormatException e) {
                return new ServerReply(Status.MALFORMED, null, new String[0]);
            }
        }

        return new ServerReply(Status.MALFORMED, null, new String[0]);
    }

    public boolean isOk() {
        return status == Status.OK;
    }

    public boolean isError() {
        return status == Status.ERROR;
    }

    /**
     * Recupere le premier argument sous forme d'entier : le {@code <count>} de
     * LIST, ou le {@code <size>} de DOWNLOAD/MOSAIC.
     *
     * @throws NumberFormatException si le premier argument n'est pas un entier
     * @throws ArrayIndexOutOfBoundsException s'il n'y a pas d'argument
     */
    public int firstArgAsInt() {
        return Integer.parseInt(args[0]);
    }
}