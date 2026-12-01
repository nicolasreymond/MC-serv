package ch.heigvd.dai.commandes;

import ch.heigvd.dai.network.ServerErrorException;
import ch.heigvd.dai.network.TileClient;
import ch.heigvd.dai.network.TileClient.SplitTile;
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
              list                                   images presentes dans la banque
              upload <fichier.bmp> [nom]             envoie une image (nom par defaut : nom du fichier)
              download <nom> [fichier.bmp]           telecharge une image (defaut : <nom>.bmp)
              remove <nom>                           supprime une image
              mosaic <nom> <rows> <cols> [sortie.bmp]
                                                     version pixel art de l'image (defaut : <nom>-mosaic.bmp)
              split <nom> <rows> <cols> [dossier]    decoupe l'image en tuiles (defaut : <nom>-tiles/)
              help                                   affiche cette aide
              quit                                   ferme la connexion""";

    static final String BANNER =
            """
              __  __   ____
             |  \\/  | / ___|        ___   ___  _ __ __   __
             | |\\/| || |     _____ / __| / _ \\| '__|\\ \\ / /
             | |  | || |___ |_____|\\__ \\|  __/| |    \\ V /
             |_|  |_| \\____|       |___/ \\___||_|     \\_/
            """;

    /** Message affiche a la connexion : banniere, serveur et etat de la banque. */
    static String welcome(String host, int port, int imageCount) {
        String bank =
                imageCount == 0
                        ? "la banque est vide, commencez par 'upload <fichier.bmp>'"
                        : imageCount + " image(s) dans la banque, 'list' pour les voir";
        return BANNER
                + "\n  Banque d'images partagee : mosaiques et decoupages a la demande.\n\n"
                + "  Connecte a " + host + ":" + port + " - " + bank + ".\n"
                + "  Tapez 'help' pour la liste des commandes, 'quit' pour sortir.\n";
    }

    @Override
    public Integer call() {
        try (TileClient client = TileClient.connect(host, port)) {
            System.out.println(welcome(host, port, client.list().size()));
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
                output.println(tiles.size() + " image(s) dans la banque");
                for (TileInfo tile : tiles) {
                    output.println("  " + tile.name() + "  " + tile.width() + "x" + tile.height());
                }
            }
            case "upload" -> {
                expectArgs(words, 1, 2, "upload <fichier.bmp> [nom]");
                Path file = Path.of(words[1]);
                String name = words.length == 3 ? words[2] : baseName(file);
                client.upload(name, readFile(file));
                output.println("Image '" + name + "' envoyee.");
            }
            case "download" -> {
                expectArgs(words, 1, 2, "download <nom> [fichier.bmp]");
                String name = words[1];
                Path file = Path.of(words.length == 3 ? words[2] : name + ".bmp");
                byte[] data = client.download(name);
                writeFile(file, data);
                output.println("Image '" + name + "' enregistree dans " + file + " (" + data.length
                        + " octets).");
            }
            case "remove" -> {
                expectArgs(words, 1, 1, "remove <nom>");
                client.remove(words[1]);
                output.println("Image '" + words[1] + "' supprimee.");
            }
            case "mosaic" -> {
                expectArgs(words, 3, 4, "mosaic <nom> <rows> <cols> [sortie.bmp]");
                String name = words[1];
                int rows = parsePositive(words[2], "rows");
                int cols = parsePositive(words[3], "cols");
                Path result = Path.of(words.length == 5 ? words[4] : name + "-mosaic.bmp");
                writeFile(result, client.mosaic(name, rows, cols));
                output.println("Mosaique " + rows + "x" + cols + " de '" + name + "' enregistree dans "
                        + result + ".");
            }
            case "split" -> {
                expectArgs(words, 3, 4, "split <nom> <rows> <cols> [dossier]");
                String name = words[1];
                int rows = parsePositive(words[2], "rows");
                int cols = parsePositive(words[3], "cols");
                Path dir = Path.of(words.length == 5 ? words[4] : name + "-tiles");
                List<SplitTile> tiles = client.split(name, rows, cols);
                createDirectory(dir);
                for (SplitTile tile : tiles) {
                    writeFile(dir.resolve(tileFileName(tile, rows, cols, name)), tile.data());
                }
                output.println(tiles.size() + " tuile(s) de '" + name + "' enregistree(s) dans " + dir
                        + ".");
            }
            default ->
                    throw new IllegalArgumentException(
                            "commande inconnue '" + words[0] + "' (tapez 'help')");
        }
    }

    /** Message lisible pour chaque code d'erreur du protocole. */
    static String describe(ErrorCode code) {
        return switch (code) {
            case NAME_TAKEN -> "une image porte deja ce nom.";
            case NOT_FOUND -> "aucune image de ce nom dans la banque.";
            case INVALID_BMP -> "le fichier n'est pas un BMP valide.";
            case BANK_EMPTY -> "la banque est vide.";
            case FILE_SIZE -> "le fichier depasse la taille maximale (20 Mo).";
            case FORBIDDEN_NAME -> "nom d'image refuse (ni espace, ni '/', ni '\\', ni '.').";
            case INVALID_GRID -> "grille invalide (plus de cases que de pixels, ou trop de tuiles).";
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

    /**
     * Meme nommage que MC-cli : "&lt;row&gt;_&lt;col&gt;_&lt;nom&gt;.bmp", indices
     * completes par des zeros pour que le tri alphabetique suive la grille.
     */
    static String tileFileName(SplitTile tile, int rows, int cols, String name) {
        int digits = Integer.toString(Math.max(rows, cols) - 1).length();
        String format = "%0" + digits + "d";
        return String.format(format, tile.row()) + "_" + String.format(format, tile.col()) + "_"
                + name + ".bmp";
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

    private static void createDirectory(Path dir) throws LocalFileException {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new LocalFileException("impossible de creer le dossier " + dir, e);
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
