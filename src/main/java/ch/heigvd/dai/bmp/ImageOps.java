package ch.heigvd.dai.bmp;

/**
 * Transformations d'image proposees par le serveur (MOSAIC, SPLIT), reprises
 * de MC-cli (PW1) : memes regles de decoupage et meme couleur moyenne.
 *
 * <p>Decoupage : la grille rows x cols divise l'image par division entiere ;
 * les pixels restants sur les bords droit et bas sont ignores.
 */
public final class ImageOps {

    private ImageOps() {}

    /**
     * Version "pixel art" de l'image : chaque case de la grille est remplie
     * avec sa propre couleur moyenne (commande mosaic de MC-cli).
     */
    public static BmpImage mosaic(BmpImage image, int rows, int cols) {
        checkGrid(image, rows, cols);
        int tileWidth = image.getWidth() / cols;
        int tileHeight = image.getHeight() / rows;

        BmpImage result = BmpImage.create(cols * tileWidth, rows * tileHeight);
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int x0 = col * tileWidth;
                int y0 = row * tileHeight;
                int[] average = averageColor(image, x0, y0, tileWidth, tileHeight);
                for (int y = y0; y < y0 + tileHeight; y++) {
                    for (int x = x0; x < x0 + tileWidth; x++) {
                        result.setPixel(x, y, average[0], average[1], average[2]);
                    }
                }
            }
        }
        return result;
    }

    /**
     * Decoupe l'image en rows x cols tuiles de meme taille (commande split de
     * MC-cli).
     *
     * @return les tuiles, indexees par [ligne][colonne] depuis le coin haut gauche
     */
    public static BmpImage[][] split(BmpImage image, int rows, int cols) {
        checkGrid(image, rows, cols);
        int tileWidth = image.getWidth() / cols;
        int tileHeight = image.getHeight() / rows;

        BmpImage[][] tiles = new BmpImage[rows][cols];
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                tiles[row][col] = image.crop(col * tileWidth, row * tileHeight, tileWidth, tileHeight);
            }
        }
        return tiles;
    }

    /** Couleur moyenne (R, V, B arrondis) de toute l'image. */
    public static int[] averageColor(BmpImage image) {
        return averageColor(image, 0, 0, image.getWidth(), image.getHeight());
    }

    /** Couleur moyenne (R, V, B arrondis) de la zone [x0, x0+w) x [y0, y0+h). */
    static int[] averageColor(BmpImage image, int x0, int y0, int w, int h) {
        long r = 0;
        long g = 0;
        long b = 0;
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                int[] rgb = image.getPixel(x, y);
                r += rgb[0];
                g += rgb[1];
                b += rgb[2];
            }
        }
        long count = (long) w * h;
        return new int[] {
                (int) Math.round((double) r / count),
                (int) Math.round((double) g / count),
                (int) Math.round((double) b / count)
        };
    }

    /** Une grille est valide si chaque case fait au moins 1 x 1 pixel. */
    public static boolean isValidGrid(BmpImage image, int rows, int cols) {
        return rows > 0 && cols > 0 && rows <= image.getHeight() && cols <= image.getWidth();
    }

    private static void checkGrid(BmpImage image, int rows, int cols) {
        if (!isValidGrid(image, rows, cols)) {
            throw new IllegalArgumentException("Grille " + rows + "x" + cols
                    + " (lignes x colonnes) invalide pour une image " + image.getWidth() + "x"
                    + image.getHeight());
        }
    }
}
