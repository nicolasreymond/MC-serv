package ch.heigvd.dai;

import ch.heigvd.dai.commandes.ClientCommand;
import ch.heigvd.dai.commandes.ServerCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;

/** Commande racine : java -jar MC-serv.jar &lt;server|client&gt; [options]. */
@Command(
        name = "MC-serv",
        mixinStandardHelpOptions = true,
        version = "MC-serv 1.0",
        description = "Banque d'images BMP partagee, avec mosaiques et decoupages a la demande.",
        subcommands = { ServerCommand.class, ClientCommand.class })
public class Main {
    public static void main(String[] args) { System.exit(new CommandLine(new Main()).execute(args)); }
}