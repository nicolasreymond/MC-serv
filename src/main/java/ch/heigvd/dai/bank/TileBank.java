package ch.heigvd.dai.bank;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Banque de tuiles BMP partagee entre tous les clients connectes.
 * Thread-safe : toutes les operations reposent sur une ConcurrentHashMap
 * avec insertion et suppression atomiques.
 */
public class TileBank {

    private final ConcurrentHashMap<String, Tile> tiles = new ConcurrentHashMap<>();

    /**
     * Ajoute une tuile si aucun nom identique n'est deja present (atomique).
     *
     * @return {@code true} si la tuile a ete ajoutee, {@code false} si le nom etait deja pris
     */
    public boolean add(Tile tile) {
        Objects.requireNonNull(tile, "Tile must not be null.");
        return tiles.putIfAbsent(tile.name(), tile) == null;
    }

    /** Recupere une tuile par son nom. */
    public Optional<Tile> get(String name) {
        if (name == null) return Optional.empty();

        return Optional.ofNullable(tiles.get(name));
    }

    /**
     * Supprime une tuile par son nom (atomique).
     *
     * @return {@code true} si la tuile existait et a ete supprimee, {@code false} sinon
     */
    public boolean remove(String name) {
        if (name == null) return false;

        return tiles.remove(name) != null;
    }

    /**
     * Retourne un instantane immuable des tuiles presentes, triees par nom.
     * Peut etre parcouru sans risque meme si d'autres clients modifient la banque.
     */
    public List<Tile> list() { return tiles.values().stream().sorted(Comparator.comparing(Tile::name)).toList(); }

    public int size() { return tiles.size(); }

    public boolean isEmpty() { return tiles.isEmpty(); }
}