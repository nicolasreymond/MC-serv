package ch.heigvd.dai.network;

import ch.heigvd.dai.protocol.ServerReply;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Cote client du protocole MC-serv (voir docs/protocol.md) : une methode par
 * commande. Les lignes de texte et les payloads BMP circulent sur le meme flux
 * d'octets, donc on lit les lignes octet par octet jusqu'au '\n' au lieu
 * d'utiliser un BufferedReader (qui avalerait le debut du payload binaire).
 *
 * <p>Peut etre construit sur n'importe quelle paire de flux, ce qui permet de
 * le tester sans socket.
 */
public class TileClient implements AutoCloseable {

    /** Port par defaut du protocole (docs/protocol.md section 2). */
    public static final int DEFAULT_PORT = 7000;

    /**
     * Taille maximale d'une image envoyee (UPLOAD) : "20MB" dans la spec.
     * On prend la lecture la plus stricte (20 000 000 octets) pour ne jamais
     * envoyer un fichier que le serveur refuserait avec ERROR 5.
     */
    public static final int MAX_PAYLOAD_BYTES = 20_000_000;

    /** Garde-fou : une ligne de reponse plus longue est consideree illisible. */
    private static final int MAX_LINE_BYTES = 8192;

    /** Une entree du listing de LIST : "&lt;name&gt; &lt;width&gt;x&lt;height&gt;". */
    public record TileInfo(String name, int width, int height) {}

    private final InputStream in;
    private final OutputStream out;
    private final Socket socket;

    /** Client sur des flux deja ouverts (tests). */
    public TileClient(InputStream in, OutputStream out) {
        this(in, out, null);
    }

    private TileClient(InputStream in, OutputStream out, Socket socket) {
        this.in = new BufferedInputStream(in);
        this.out = new BufferedOutputStream(out);
        this.socket = socket;
    }

    /** Ouvre une connexion TCP vers le serveur. */
    public static TileClient connect(String host, int port) throws IOException {
        Socket socket = new Socket(host, port);
        try {
            return new TileClient(socket.getInputStream(), socket.getOutputStream(), socket);
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    /** LIST : les images actuellement dans la banque. */
    public List<TileInfo> list() throws IOException {
        sendLine("LIST");
        int count = expectCount(expectOk());
        List<TileInfo> tiles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            tiles.add(parseTileInfo(readLine()));
        }
        return tiles;
    }

    /** UPLOAD : envoie une image BMP sous le nom donne. */
    public void upload(String name, byte[] bmp) throws IOException {
        checkName(name);
        checkPayloadSize(bmp);
        sendLine("UPLOAD " + name + " " + bmp.length, bmp);
        expectOk();
    }

    /** DOWNLOAD : recupere le contenu BMP d'une image. */
    public byte[] download(String name) throws IOException {
        checkName(name);
        sendLine("DOWNLOAD " + name);
        return readPayload(expectOk());
    }

    /** REMOVE : supprime une image de la banque. */
    public void remove(String name) throws IOException {
        checkName(name);
        sendLine("REMOVE " + name);
        expectOk();
    }

    /**
     * MOSAIC : version "pixel art" d'une image de la banque, decoupee en
     * rows x cols cases remplies chacune de leur couleur moyenne.
     *
     * @return le BMP resultat
     */
    public byte[] mosaic(String name, int rows, int cols) throws IOException {
        checkName(name);
        checkGrid(rows, cols);
        sendLine("MOSAIC " + name + " " + rows + " " + cols);
        return readPayload(expectOk());
    }

    /** Une tuile renvoyee par SPLIT, avec sa position dans la grille. */
    public record SplitTile(int row, int col, byte[] data) {}

    /**
     * SPLIT : decoupe une image de la banque en rows x cols tuiles.
     *
     * @return les tuiles, dans l'ordre envoye par le serveur
     */
    public List<SplitTile> split(String name, int rows, int cols) throws IOException {
        checkName(name);
        checkGrid(rows, cols);
        sendLine("SPLIT " + name + " " + rows + " " + cols);
        int count = expectCount(expectOk());
        if (count > rows * cols) {
            throw new IOException("Le serveur annonce " + count + " tuiles pour une grille "
                    + rows + "x" + cols);
        }
        List<SplitTile> tiles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            tiles.add(readSplitTile(rows, cols));
        }
        return tiles;
    }

    @Override
    public void close() throws IOException {
        if (socket != null) {
            socket.close();
        } else {
            try {
                out.close();
            } finally {
                in.close();
            }
        }
    }

    // --- Envoi -----------------------------------------------------------------

    private void sendLine(String line) throws IOException {
        sendLine(line, null);
    }

    /** Envoie une ligne de commande, suivie si besoin de son payload binaire. */
    private void sendLine(String line, byte[] payload) throws IOException {
        out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        if (payload != null) {
            out.write(payload);
        }
        out.flush();
    }

    // --- Reception ---------------------------------------------------------------

    /**
     * Lit la premiere ligne de reponse et verifie que c'est un OK.
     *
     * @throws ServerErrorException si le serveur a repondu ERROR
     * @throws IOException si la ligne est illisible
     */
    private ServerReply expectOk() throws IOException {
        String line = readLine();
        ServerReply reply = ServerReply.parse(line);
        switch (reply.status()) {
            case OK:
                return reply;
            case ERROR:
                throw new ServerErrorException(reply.errorCode());
            default:
                throw new IOException("Reponse illisible du serveur : \"" + line + "\"");
        }
    }

    /** Le &lt;count&gt; ou &lt;size&gt; qui suit OK, verifie (entier >= 0). */
    private int expectCount(ServerReply reply) throws IOException {
        try {
            int value = reply.firstArgAsInt();
            if (value < 0) {
                throw new IOException("Valeur negative dans la reponse du serveur : " + value);
            }
            return value;
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            throw new IOException("Reponse OK sans nombre valide du serveur", e);
        }
    }

    /** Lit les &lt;size&gt; octets annonces par "OK &lt;size&gt;". */
    private byte[] readPayload(ServerReply reply) throws IOException {
        int size = expectCount(reply);
        byte[] data = in.readNBytes(size);
        if (data.length != size) {
            throw new EOFException(
                    "Connexion fermee pendant le payload (" + data.length + "/" + size + " octets)");
        }
        return data;
    }

    /** Lit "&lt;row&gt; &lt;col&gt; &lt;size&gt;" puis les &lt;size&gt; octets d'une tuile de SPLIT. */
    private SplitTile readSplitTile(int rows, int cols) throws IOException {
        String line = readLine();
        String[] parts = line.trim().split("\\s+");
        try {
            if (parts.length == 3) {
                int row = Integer.parseInt(parts[0]);
                int col = Integer.parseInt(parts[1]);
                int size = Integer.parseInt(parts[2]);
                if (row >= 0 && row < rows && col >= 0 && col < cols && size >= 0) {
                    byte[] data = in.readNBytes(size);
                    if (data.length != size) {
                        throw new EOFException("Connexion fermee pendant une tuile de SPLIT");
                    }
                    return new SplitTile(row, col, data);
                }
            }
        } catch (NumberFormatException e) {
            // ligne invalide, traitee ci-dessous
        }
        throw new IOException("Ligne de SPLIT illisible : \"" + line + "\"");
    }

    /** Lit une ligne terminee par '\n' (sans le '\n', ni un eventuel '\r'). */
    private String readLine() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != '\n') {
            if (b == -1) {
                throw new EOFException("Connexion fermee par le serveur");
            }
            if (buffer.size() >= MAX_LINE_BYTES) {
                throw new IOException("Ligne de reponse trop longue");
            }
            buffer.write(b);
        }
        String line = buffer.toString(StandardCharsets.UTF_8);
        return line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
    }

    private static TileInfo parseTileInfo(String line) throws IOException {
        String[] parts = line.trim().split("\\s+");
        if (parts.length == 2) {
            String[] dims = parts[1].split("x");
            if (dims.length == 2) {
                try {
                    return new TileInfo(parts[0], Integer.parseInt(dims[0]), Integer.parseInt(dims[1]));
                } catch (NumberFormatException e) {
                    // ligne invalide, traitee ci-dessous
                }
            }
        }
        throw new IOException("Ligne de LIST illisible : \"" + line + "\"");
    }

    /**
     * Convention de nommage de la spec : ni espace, ni '/', ni '\\', ni '.'
     * (le nom sert de nom de fichier au telechargement).
     */
    private static void checkName(String name) {
        if (name == null || !name.matches("[^\\s/\\\\.]+")) {
            throw new IllegalArgumentException(
                    "Nom d'image invalide (ni espace, ni '/', ni '\\', ni '.') : \"" + name + "\"");
        }
    }

    private static void checkGrid(int rows, int cols) {
        if (rows <= 0 || cols <= 0) {
            throw new IllegalArgumentException("rows et cols doivent etre > 0");
        }
    }

    private static void checkPayloadSize(byte[] payload) {
        if (payload.length > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Fichier trop gros (" + payload.length
                    + " octets, maximum " + MAX_PAYLOAD_BYTES + ")");
        }
    }
}
