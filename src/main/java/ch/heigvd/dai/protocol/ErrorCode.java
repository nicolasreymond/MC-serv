package ch.heigvd.dai.protocol;

/**
 * Codes d'erreur du protocole MC-serv (voir docs/protocol.md).
 *
 * <p>Le code 4 (banque vide) n'est plus utilise depuis que MOSAIC travaille sur
 * une image de la banque ; le numero reste reserve pour ne pas decaler les autres.
 */
public enum ErrorCode {
    NAME_TAKEN(1),
    NOT_FOUND(2),
    INVALID_BMP(3),
    FILE_SIZE(5),
    FORBIDDEN_NAME(6),
    INVALID_GRID(7),
    UNKNOWN_COMMAND(8);

    private final int code;

    ErrorCode(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * Retrouve l'enum a partir du numero recu sur le fil.
     *
     * @param code le code numerique recu (ex. 1 pour NAME_TAKEN)
     * @return l'{@link ErrorCode} correspondant, ou {@code null} si aucun ne
     *     correspond (code inconnu du protocole)
     */
    public static ErrorCode fromCode(int code) {
        for (ErrorCode value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return null;
    }
}
