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
    assertTrue(out.contains("1 tuile(s)"));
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
    assertTrue(out.contains("aucune tuile de ce nom"));
    assertTrue(out.contains("'forest' supprimee"));
  }

  @Test
  void newErrorCodesHaveReadableMessages() throws IOException {
    Path target = dir.resolve("target.bmp");
    Files.write(target, new byte[] {'B', 'M'});
    String out = run("mosaic 9999 9999 " + target + " " + dir.resolve("out.bmp") + "\n",
        "ERROR 7\n");
    assertTrue(out.contains("la grille est plus grande que l'image cible"));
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
    String out = run("remove\nmosaic 0 2 a.bmp b.bmp\nfly\n", "");
    assertTrue(out.contains("usage : remove <nom>"));
    assertTrue(out.contains("cols doit etre un entier > 0"));
    assertTrue(out.contains("commande inconnue 'fly'"));
    assertEquals(0, sent.size());
  }

  @Test
  void lostConnectionStopsRepl() throws IOException {
    String out = run("list\nlist\n", "");
    assertTrue(out.contains("Connexion au serveur perdue"));
    assertFalse(connectionAlive);
  }
}
