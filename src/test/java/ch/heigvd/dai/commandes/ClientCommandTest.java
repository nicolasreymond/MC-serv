package ch.heigvd.dai.commandes;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.heigvd.dai.network.TileClient;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Teste le REPL avec une saisie simulee et un serveur aux reponses fixes. */
class ClientCommandTest {

    @TempDir Path dir;

    private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
    private final ByteArrayOutputStream screen = new ByteArrayOutputStream();
    private boolean connectionAlive;

    private String run(String userInput, byte[] serverBytes) throws IOException {
        TileClient client = new TileClient(new ByteArrayInputStream(serverBytes), sent);
        connectionAlive = ClientCommand.repl(
                new BufferedReader(new StringReader(userInput)),
                new PrintStream(screen, true, StandardCharsets.UTF_8),
                client);
        return screen.toString(StandardCharsets.UTF_8);
    }

    private String run(String userInput, String serverText) throws IOException {
        return run(userInput, serverText.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void listPrintsTiles() throws IOException {
        String out = run("list\nquit\n", "OK 1\nforest 400x300\n");
        assertTrue(out.contains("1 image(s)"));
        assertTrue(out.contains("forest  400x300"));
        assertTrue(connectionAlive);
    }

    @Test
    void uploadUsesFileNameAsDefaultTileName() throws IOException {
        Path file = dir.resolve("forest.bmp");
        Files.write(file, new byte[] {'B', 'M'});

        String out = run("upload " + file + "\n", "OK\n");

        assertTrue(sent.toString(StandardCharsets.UTF_8).startsWith("UPLOAD forest 2\n"));
        assertTrue(out.contains("'forest' envoyee"));
    }

    @Test
    void downloadWritesFile() throws IOException {
        Path file = dir.resolve("out.bmp");
        byte[] reply = "OK 3\nBM!".getBytes(StandardCharsets.UTF_8);

        run("download forest " + file + "\n", reply);

        assertArrayEquals(new byte[] {'B', 'M', '!'}, Files.readAllBytes(file));
    }

    @Test
    void serverErrorIsShownAndReplContinues() throws IOException {
        String out = run("remove unicorn\nremove forest\n", "ERROR 2\nOK\n");
        assertTrue(out.contains("aucune image de ce nom"));
        assertTrue(out.contains("'forest' supprimee"));
    }

    @Test
    void mosaicWritesResultFile() throws IOException {
        Path out = dir.resolve("forest-mosaic.bmp");
        String screenText = run("mosaic forest 32 48 " + out + "\n", "OK 3\nBM!");
        assertTrue(sent.toString(StandardCharsets.UTF_8).startsWith("MOSAIC forest 32 48\n"));
        assertArrayEquals(new byte[] {'B', 'M', '!'}, Files.readAllBytes(out));
        assertTrue(screenText.contains("Mosaique 32x48 de 'forest'"));
    }

    @Test
    void splitWritesTilesWithMcCliNames() throws IOException {
        Path tilesDir = dir.resolve("tiles");
        byte[] reply = "OK 2\n0 0 2\nBM0 1 3\nBM!".getBytes(StandardCharsets.UTF_8);

        String out = run("split forest 1 2 " + tilesDir + "\n", reply);

        assertArrayEquals(new byte[] {'B', 'M'}, Files.readAllBytes(tilesDir.resolve("0_0_forest.bmp")));
        assertArrayEquals(new byte[] {'B', 'M', '!'},
                Files.readAllBytes(tilesDir.resolve("0_1_forest.bmp")));
        assertTrue(out.contains("2 tuile(s) de 'forest'"));
    }

    @Test
    void tileNamesAreZeroPaddedLikeMcCli() {
        TileClient.SplitTile tile = new TileClient.SplitTile(3, 7, new byte[0]);
        assertEquals("03_07_forest.bmp", ClientCommand.tileFileName(tile, 12, 4, "forest"));
        assertEquals("3_7_forest.bmp", ClientCommand.tileFileName(tile, 4, 8, "forest"));
    }

    @Test
    void invalidGridErrorHasReadableMessage() throws IOException {
        String out = run("mosaic forest 9999 9999\n", "ERROR 7\n");
        assertTrue(out.contains("grille invalide"));
    }

    @Test
    void missingLocalFileDoesNotTouchServer() throws IOException {
        String out = run("upload " + dir.resolve("nope.bmp") + "\n", "");
        assertTrue(out.contains("impossible de lire"));
        assertEquals(0, sent.size());
        assertTrue(connectionAlive);
    }

    @Test
    void badUsageAndUnknownCommand() throws IOException {
        String out = run("remove\nmosaic forest 2 0\nsplit forest x 2\nfly\n", "");
        assertTrue(out.contains("usage : remove <nom>"));
        assertTrue(out.contains("cols doit etre un entier > 0"));
        assertTrue(out.contains("rows doit etre un entier > 0"));
        assertTrue(out.contains("commande inconnue 'fly'"));
        assertEquals(0, sent.size());
    }

    @Test
    void lostConnectionStopsRepl() throws IOException {
        String out = run("list\nlist\n", "");
        assertTrue(out.contains("Connexion au serveur perdue"));
        assertFalse(connectionAlive);
    }

    @Test
    void welcomeShowsServerAndBankState() {
        String empty = ClientCommand.welcome("10.0.0.5", 7000, 0);
        assertTrue(empty.startsWith(ClientCommand.BANNER));
        assertTrue(empty.contains("10.0.0.5:7000"));
        assertTrue(empty.contains("la banque est vide"));

        assertTrue(ClientCommand.welcome("localhost", 7000, 3).contains("3 image(s) dans la banque"));
    }
}
