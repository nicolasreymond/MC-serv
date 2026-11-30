package ch.heigvd.dai.commandes;

import ch.heigvd.dai.network.ServerErrorException;
import ch.heigvd.dai.network.TileClient;
import ch.heigvd.dai.network.TileClient.TileInfo;
import ch.heigvd.dai.protocol.ErrorCode;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

/**
 * Sous-commande "client" : se connecte au serveur puis ouvre un REPL qui
 * traduit les commandes tapees par l'utilisateur en appels {@link TileClient}.
 */
@Command(
    name = "client",
    mixinStandardHelpOptions = true,
    description = "Se connecte a un serveur MC-serv et ouvre un shell interactif.")
public class ClientCommand implements Callable<Integer> {

  @Option(
      names = {"-H", "--host"},
      defaultValue = "localhost",
      description = "Adresse du serveur (defaut : ${DEFAULT-VALUE}).")
  String host;

  @Option(
      names = {"-p", "--port"},
      defaultValue = "" + TileClient.DEFAULT_PORT,
      description = "Port du serveur (defaut : ${DEFAULT-VALUE}).")
  int port;

  static final String HELP =
      """
      Commandes disponibles :
        list                                   tuiles presentes dans la banque
        upload <fichier.bmp> [nom]             envoie une tuile (nom par defaut : nom du fichier)
        download <nom> [fichier.bmp]           telecharge une tuile (defaut : <nom>.bmp)
        remove <nom>                           supprime une tuile
        mosaic <cols> <rows> <cible.bmp> <sortie.bmp>
                                               construit une mosaique de l'image cible
        help                                   affiche cette aide
        quit                                   ferme la connexion""";

  @Override
  public Integer call() {
    try (TileClient client = TileClient.connect(host, port)) {
      System.out.println("Connecte a " + host + ":" + port + ". Tapez 'help' pour l'aide.");
      BufferedReader input =
          new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
      return repl(input, System.out, client) ? 0 : 1;
    } catch (IOException e) {
      System.err.println("Impossible de joindre " + host + ":" + port + " : " + e.getMessage());
      return 1;
    }
  }

  /**
   * Boucle lecture / execution / affichage, jusqu'a "quit" ou la fin de
   * l'entree. Separee de {@link #call()} pour etre testable sans terminal.
   *
   * @return false si la connexion au serveur a ete perdue
   */
  static boolean repl(BufferedReader input, PrintStream output, TileClient client)
      throws IOException {
    while (true) {
      output.print("> ");
      output.flush();
      String line = input.readLine();
      if (line == null) {
        return true;
      }
      String[] words = line.trim().split("\\s+");
      if (words[0].isEmpty()) {
        continue;
      }
      if (words[0].equalsIgnoreCase("quit") || words[0].equalsIgnoreCase("exit")) {
        return true;
      }
      try {
        execute(words, output, client);
      } catch (ServerErrorException e) {
        output.println("Erreur : " + describe(e.errorCode()));
      } catch (IllegalArgumentException | LocalFileException e) {
        // Saisie ou fichier local invalide : la connexion reste valable.
        output.println("Erreur : " + e.getMessage());
      } catch (IOException e) {
        output.println("Connexion au serveur perdue : " + e.getMessage());
        return false;
      }
    }
  }

  private static void execute(String[] words, PrintStream output, TileClient client)
      throws IOException {
    String command = words[0].toLowerCase();
    switch (command) {
      case "help" -> output.println(HELP);
      case "list" -> {
        expectArgs(words, 0, 0, "list");
        List<TileInfo> tiles = client.list();
        output.println(tiles.size() + " tuile(s) dans la banque");
        for (TileInfo tile : tiles) {
          output.println("  " + tile.name() + "  " + tile.width() + "x" + tile.height());
        }
      }
      case "upload" -> {
        expectArgs(words, 1, 2, "upload <fichier.bmp> [nom]");
        Path file = Path.of(words[1]);
        String name = words.length == 3 ? words[2] : baseName(file);
        client.upload(name, readFile(file));
        output.println("Tuile '" + name + "' envoyee.");
      }
      case "download" -> {
        expectArgs(words, 1, 2, "download <nom> [fichier.bmp]");
        String name = words[1];
        Path file = Path.of(words.length == 3 ? words[2] : name + ".bmp");
        byte[] data = client.download(name);
        writeFile(file, data);
        output.println("Tuile '" + name + "' enregistree dans " + file + " (" + data.length
            + " octets).");
      }
      case "remove" -> {
        expectArgs(words, 1, 1, "remove <nom>");
        client.remove(words[1]);
        output.println("Tuile '" + words[1] + "' supprimee.");
      }
      case "mosaic" -> {
        expectArgs(words, 4, 4, "mosaic <cols> <rows> <cible.bmp> <sortie.bmp>");
        int cols = parsePositive(words[1], "cols");
        int rows = parsePositive(words[2], "rows");
        Path target = Path.of(words[3]);
        Path result = Path.of(words[4]);
        byte[] data = client.mosaic(cols, rows, readFile(target));
        writeFile(result, data);
        output.println("Mosaique " + cols + "x" + rows + " enregistree dans " + result + ".");
      }
      default ->
          throw new IllegalArgumentException(
              "commande inconnue '" + words[0] + "' (tapez 'help')");
    }
  }

  /** Message lisible pour chaque code d'erreur du protocole. */
  static String describe(ErrorCode code) {
    return switch (code) {
      case NAME_TAKEN -> "une tuile porte deja ce nom.";
      case NOT_FOUND -> "aucune tuile de ce nom dans la banque.";
      case INVALID_BMP -> "le fichier n'est pas un BMP valide.";
      case BANK_EMPTY -> "la banque est vide, impossible de construire une mosaique.";
      case FILE_SIZE -> "le fichier depasse la taille maximale (20 Mo).";
      case FORBIDDEN_NAME -> "nom de tuile refuse (ni espace, ni '/', ni '\\', ni '.').";
      case INVALID_GRID -> "la grille est plus grande que l'image cible.";
      case UNKNOWN_COMMAND -> "le serveur n'a pas compris la commande.";
    };
  }

  private static void expectArgs(String[] words, int min, int max, String usage) {
    int count = words.length - 1;
    if (count < min || count > max) {
      throw new IllegalArgumentException("usage : " + usage);
    }
  }

  private static int parsePositive(String value, String label) {
    try {
      int n = Integer.parseInt(value);
      if (n > 0) {
        return n;
      }
    } catch (NumberFormatException e) {
      // traite ci-dessous
    }
    throw new IllegalArgumentException(label + " doit etre un entier > 0 : '" + value + "'");
  }

  /** "photos/forest.bmp" -> "forest". */
  private static String baseName(Path file) {
    String name = file.getFileName().toString();
    int dot = name.lastIndexOf('.');
    return dot > 0 ? name.substring(0, dot) : name;
  }

  private static byte[] readFile(Path file) throws LocalFileException {
    try {
      return Files.readAllBytes(file);
    } catch (IOException e) {
      throw new LocalFileException("impossible de lire " + file, e);
    }
  }

  private static void writeFile(Path file, byte[] data) throws LocalFileException {
    try {
      Files.write(file, data);
    } catch (IOException e) {
      throw new LocalFileException("impossible d'ecrire " + file, e);
    }
  }

  /** Erreur sur un fichier local : a distinguer d'une coupure reseau. */
  static class LocalFileException extends IOException {
    LocalFileException(String message, IOException cause) {
      super(message, cause);
    }
  }
}
