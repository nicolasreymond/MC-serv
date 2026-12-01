package ch.heigvd.dai.protocol;

import ch.heigvd.dai.bank.Tile;
import ch.heigvd.dai.bank.TileBank;
import ch.heigvd.dai.bmp.BmpImage;
import ch.heigvd.dai.bmp.ImageOps;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * Logique serveur du protocole MC-serv, decouplee des sockets.
 * Travaille sur des flux generiques pour etre testable en JUnit sans reseau.
 */
public class ProtocolHandler {

    /** Limite de securite pour un payload BMP (20 Mo, alignee sur TileClient.MAX_PAYLOAD_BYTES). */
    public static final int MAX_PAYLOAD_SIZE = 20_000_000;

    /** Nombre maximal de tuiles renvoyees par un SPLIT (rows x cols). */
    public static final int MAX_SPLIT_TILES = 1024;

    private final TileBank bank;

    public ProtocolHandler(TileBank bank) { this.bank = bank; }

    /** Traite les requetes successives d'un client jusqu'a la fermeture du flux (EOF). */
    public void handle(InputStream in, OutputStream out) throws IOException {
        String line;
        while ((line = FrameIO.readLine(in)) != null) {
            Request request = Request.parse(line);
            boolean keepGoing = switch (request.command()) {
                case LIST -> handleList(request, out);
                case UPLOAD -> handleUpload(request, in, out);
                case DOWNLOAD -> handleDownload(request, out);
                case REMOVE -> handleRemove(request, out);
                case MOSAIC -> handleMosaic(request, out);
                case SPLIT -> handleSplit(request, out);
                case UNKNOWN -> {
                    FrameIO.writeResponse(out, Response.error(ErrorCode.UNKNOWN_COMMAND));
                    yield true;
                }
            };
            if (!keepGoing) return;
        }
    }

    private boolean handleList(Request request, OutputStream out) throws IOException {
        if (request.argCount() != 0) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.UNKNOWN_COMMAND));
            return true;
        }

        List<Tile> tiles = bank.list();
        if (tiles.isEmpty()) {
            FrameIO.writeResponse(out, Response.ok("0"));
            return true;
        }

        StringBuilder body = new StringBuilder();
        body.append(tiles.size());
        for (Tile tile : tiles)
            body.append('\n').append(tile.name()).append(' ').append(tile.width()).append('x').append(tile.height());

        FrameIO.writeResponse(out, Response.ok(body.toString()));
        return true;
    }

    private boolean handleUpload(Request request, InputStream in, OutputStream out) throws IOException {
        if (request.argCount() != 2) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.UNKNOWN_COMMAND));
            return true;
        }

        String name = request.arg(0);
        long size = parsePositiveLong(request.arg(1));
        if (size <= 0) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.UNKNOWN_COMMAND));
            return true;
        }
        if (size > MAX_PAYLOAD_SIZE) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.FILE_SIZE));
            // On ferme la connexion car on refuse de drainer un payload hors limite
            return false;
        }

        // Toujours lire exactement `size` octets pour garder le flux synchronise
        byte[] payload = FrameIO.readExactBytes(in, (int) size);

        if (!isValidTileName(name)) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.FORBIDDEN_NAME));
            return true;
        }
        if (bank.get(name).isPresent()) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.NAME_TAKEN));
            return true;
        }

        BmpImage image;
        try {
            image = BmpImage.readFrom(new ByteArrayInputStream(payload));
        } catch (IOException e) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.INVALID_BMP));
            return true;
        }

        int[] avgColor = ImageOps.averageColor(image);
        Tile tile = new Tile(name, image.getWidth(), image.getHeight(), payload, avgColor);
        if (!bank.add(tile)) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.NAME_TAKEN));
            return true;
        }

        FrameIO.writeResponse(out, Response.ok());
        return true;
    }

    private boolean handleDownload(Request request, OutputStream out) throws IOException {
        if (request.argCount() != 1) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.UNKNOWN_COMMAND));
            return true;
        }

        Optional<Tile> maybeTile = bank.get(request.arg(0));
        if (maybeTile.isEmpty()) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.NOT_FOUND));
            return true;
        }

        byte[] data = maybeTile.get().data();
        FrameIO.writeResponse(out, Response.ok(Integer.toString(data.length)), data);
        return true;
    }

    private boolean handleRemove(Request request, OutputStream out) throws IOException {
        if (request.argCount() != 1) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.UNKNOWN_COMMAND));
            return true;
        }

        if (!bank.remove(request.arg(0))) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.NOT_FOUND));
            return true;
        }

        FrameIO.writeResponse(out, Response.ok());
        return true;
    }

    /** MOSAIC &lt;name&gt; &lt;rows&gt; &lt;cols&gt; : version pixel art d'une image de la banque. */
    private boolean handleMosaic(Request request, OutputStream out) throws IOException {
        Optional<GridRequest> grid = parseGridRequest(request, out);
        if (grid.isEmpty()) return true;

        BmpImage mosaic = ImageOps.mosaic(grid.get().image(), grid.get().rows(), grid.get().cols());
        byte[] bytes = toBytes(mosaic);
        FrameIO.writeResponse(out, Response.ok(Integer.toString(bytes.length)), bytes);
        return true;
    }

    /**
     * SPLIT &lt;name&gt; &lt;rows&gt; &lt;cols&gt; : renvoie toutes les tuiles,
     * chacune precedee de sa ligne "&lt;row&gt; &lt;col&gt; &lt;size&gt;".
     */
    private boolean handleSplit(Request request, OutputStream out) throws IOException {
        Optional<GridRequest> grid = parseGridRequest(request, out);
        if (grid.isEmpty()) return true;

        int rows = grid.get().rows();
        int cols = grid.get().cols();
        if ((long) rows * cols > MAX_SPLIT_TILES) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.INVALID_GRID));
            return true;
        }

        BmpImage[][] tiles = ImageOps.split(grid.get().image(), rows, cols);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                byte[] bytes = toBytes(tiles[row][col]);
                body.write((row + " " + col + " " + bytes.length + "\n").getBytes(StandardCharsets.UTF_8));
                body.write(bytes);
            }
        }
        FrameIO.writeResponse(out, Response.ok(Integer.toString(rows * cols)), body.toByteArray());
        return true;
    }

    /** Image de la banque et grille demandees par MOSAIC ou SPLIT, deja verifiees. */
    private record GridRequest(BmpImage image, int rows, int cols) {}

    /**
     * Verifie "&lt;name&gt; &lt;rows&gt; &lt;cols&gt;" et charge l'image. En cas
     * d'erreur, la reponse ERROR est deja envoyee et le resultat est vide.
     */
    private Optional<GridRequest> parseGridRequest(Request request, OutputStream out) throws IOException {
        Integer rows = request.argCount() == 3 ? parseInt(request.arg(1)) : null;
        Integer cols = request.argCount() == 3 ? parseInt(request.arg(2)) : null;
        if (rows == null || cols == null) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.UNKNOWN_COMMAND));
            return Optional.empty();
        }

        Optional<Tile> tile = bank.get(request.arg(0));
        if (tile.isEmpty()) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.NOT_FOUND));
            return Optional.empty();
        }

        BmpImage image = BmpImage.readFrom(new ByteArrayInputStream(tile.get().data()));
        if (!ImageOps.isValidGrid(image, rows, cols)) {
            FrameIO.writeResponse(out, Response.error(ErrorCode.INVALID_GRID));
            return Optional.empty();
        }
        return Optional.of(new GridRequest(image, rows, cols));
    }

    private static byte[] toBytes(BmpImage image) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        image.writeTo(bytes);
        return bytes.toByteArray();
    }

    /** Entier (eventuellement negatif ou nul), ou null si ce n'est pas un entier. */
    private static Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isValidTileName(String name) {
        return name != null && name.matches("[^\\s/\\\\.]+");
    }

    private static long parsePositiveLong(String s) {
        try {
            long value = Long.parseLong(s);
            return value > 0 ? value : -1;
        } catch (NumberFormatException e) { return -1; }
    }
}