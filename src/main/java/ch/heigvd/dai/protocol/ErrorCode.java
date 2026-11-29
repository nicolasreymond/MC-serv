package ch.heigvd.dai.protocol;

/** Codes d'erreur du protocole MC-serv (voir docs/protocol.md). */
public enum ErrorCode {
  NAME_TAKEN(1),
  NOT_FOUND(2),
  INVALID_BMP(3),
  BANK_EMPTY(4),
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
}
