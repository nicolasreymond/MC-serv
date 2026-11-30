package ch.heigvd.dai.commandes;

import ch.heigvd.dai.bank.TileBank;
import ch.heigvd.dai.network.TileServer;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

/**
 * Sous-commande "server" : demarre le serveur TCP MC-serv avec une banque de
 * tuiles partagee entre tous les clients connectes.
 */
@Command(
        name = "server",
        mixinStandardHelpOptions = true,
        description = "Demarre le serveur TCP MC-serv.")
public class ServerCommand implements Callable<Integer> {

    @Option(
            names = {"-p", "--port"},
            defaultValue = "" + TileServer.DEFAULT_PORT,
            description = "Port d'ecoute du serveur (defaut : ${DEFAULT-VALUE}).")
    int port;

    @Override
    public Integer call() {
        if (port < 1 || port > 65535) {
            System.err.println("Port invalide : " + port + " (doit etre compris entre 1 et 65535).");
            return 1;
        }

        TileBank bank = new TileBank();
        TileServer server = new TileServer(port, bank);

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "server-shutdown"));
        return server.start() ? 0 : 1;
    }
}