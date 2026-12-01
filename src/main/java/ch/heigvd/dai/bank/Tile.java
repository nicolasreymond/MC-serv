package ch.heigvd.dai.bank;

import java.util.Objects;

/**
 * Une image BMP stockee dans la banque partagee, telle qu'elle a ete envoyee.
 *
 * <p>Le tableau d'octets est copie a la construction et a la lecture : une image
 * de la banque ne peut pas etre modifiee de l'exterieur.
 *
 * @param name nom unique de l'image dans la banque
 * @param width largeur en pixels
 * @param height hauteur en pixels
 * @param data contenu complet du fichier BMP
 */
public record Tile(String name, int width, int height, byte[] data) {

    public Tile {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Le nom de l'image ne doit pas etre vide.");
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Les dimensions de l'image doivent etre positives.");

        Objects.requireNonNull(data, "Le contenu de l'image ne doit pas etre null.");

        data = data.clone();
    }

    @Override
    public byte[] data() { return data.clone(); }
}