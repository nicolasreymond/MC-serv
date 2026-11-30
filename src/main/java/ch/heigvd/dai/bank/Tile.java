package ch.heigvd.dai.bank;

import java.util.Objects;

/**
 * Une tuile BMP stockee dans la banque partagee, accompagnee de ses dimensions
 * et de sa couleur moyenne RGB precalculee a l'upload (voir docs/protocol.md).
 */
public record Tile(String name, int width, int height, byte[] data, int[] averageColor) {

    public Tile {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Tile name must not be blank.");
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Tile dimensions must be positive.");

        Objects.requireNonNull(data, "Tile data must not be null.");
        Objects.requireNonNull(averageColor, "Tile average color must not be null.");
        if (averageColor.length != 3) throw new IllegalArgumentException("Average color must have 3 RGB components.");

        data = data.clone();
        averageColor = averageColor.clone();
    }

    @Override
    public byte[] data() { return data.clone(); }

    @Override
    public int[] averageColor() { return averageColor.clone(); }
}