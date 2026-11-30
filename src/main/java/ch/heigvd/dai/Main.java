package ch.heigvd.dai;

import ch.heigvd.dai.commandes.ClientCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;

/** Commande racine : java -jar MC-serv.jar &lt;server|client&gt; [options]. */
@Command(
    name = "MC-serv",
    mixinStandardHelpOptions = true,
    version = "MC-serv 1.0",
    description = "Banque partagee de tuiles BMP et generateur de mosaiques.",
    // TODO(serveur) : ajouter ServerCommand.class
    subcommands = {ClientCommand.class})
public class Main {

  public static void main(String[] args) {
    System.exit(new CommandLine(new Main()).execute(args));
  }
}
