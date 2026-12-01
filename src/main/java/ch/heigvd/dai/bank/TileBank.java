package ch.heigvd.dai.bank;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Banque d'images BMP partagee entre tous les clients connectes.
 * Thread-safe : toutes les operations reposent sur une ConcurrentHashMap
 * avec insertion et suppression atomiques.
 */
public class TileBank {

    private final ConcurrentHashMap<String, Tile> tiles = new ConcurrentHashMap<>();

    /**
     * Ajoute une image si aucun nom identique n'est deja present (atomique).
     *
     * @return {@code true} si l'image a ete ajoutee, {@code false} si le nom etait deja pris
     */
    public boolean add(Tile tile) {
        Objects.requireNonNull(tile, "L'image ne doit pas etre null.");
        return tiles.putIfAbsent(tile.name(), tile) == null;
    }

    /** Recupere une image par son nom. */
    public Optional<Tile> get(String name) {
        if (name == null) return Optional.empty();

        return Optional.ofNullable(tiles.get(name));
    }

    /**
     * Supprime une image par son nom (atomique).
     *
     * @return {@code true} si l'image existait et a ete supprimee, {@code false} sinon
     */
    public boolean remove(String name) {
        if (name == null) return false;

        return tiles.remove(name) != null;
    }

    /**
     * Retourne un instantane immuable des images presentes, triees par nom.
     * Peut etre parcouru sans risque meme si d'autres clients modifient la banque.
     */
    public List<Tile> list() { return tiles.values().stream().sorted(Comparator.comparing(Tile::name)).toList(); }

    /** Nombre d'images dans la banque. */
    public int size() { return tiles.size(); }

    /** {@code true} si la banque ne contient aucune image. */
    public boolean isEmpty() { return tiles.isEmpty(); }
}