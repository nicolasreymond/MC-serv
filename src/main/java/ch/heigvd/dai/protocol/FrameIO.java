package ch.heigvd.dai.protocol;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Lecture/ecriture bas niveau du protocole MC-serv :
 * - lignes UTF-8 terminees par '\n' (sans BufferedReader pour ne pas consommer les octets BMP),
 * - payloads binaires lus en nombre d'octets exact.
 */
public final class FrameIO {

    private static final int MAX_LINE_LENGTH = 8192;

    private FrameIO() {}

    /**
     * Lit une ligne UTF-8 jusqu'a '\n' (supprime un eventuel '\r' final).
     * Retourne {@code null} si le flux est ferme proprement (EOF avant le premier octet).
     */
    public static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (buf.size() >= MAX_LINE_LENGTH) {
                throw new IOException("Ligne de commande plus longue que " + MAX_LINE_LENGTH + " octets.");
            }
            buf.write(b);
        }

        if (b == -1 && buf.size() == 0) return null;

        byte[] bytes = buf.toByteArray();
        int len = bytes.length;
        if (len > 0 && bytes[len - 1] == '\r') len--;

        return new String(bytes, 0, len, StandardCharsets.UTF_8);
    }

    /** Lit exactement {@code length} octets, ou leve EOFException si le flux coupe avant. */
    public static byte[] readExactBytes(InputStream in, int length) throws IOException {
        if (length < 0) throw new IllegalArgumentException("La taille des donnees ne peut pas etre negative : " + length);
        byte[] data = in.readNBytes(length);
        if (data.length < length)
            throw new EOFException("Fin de flux inattendue : " + length + " octets attendus, " + data.length + " recus");

        return data;
    }

    /** Ecrit un en-tete deja termine par '\n' (issu de Response) et flush. */
    public static void writeResponse(OutputStream out, String header) throws IOException {
        out.write(header.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    /** Ecrit un en-tete (termine par '\n') suivi de sa charge binaire et flush. */
    public static void writeResponse(OutputStream out, String header, byte[] payload) throws IOException {
        out.write(header.getBytes(StandardCharsets.UTF_8));
        out.write(payload);
        out.flush();
    }
}