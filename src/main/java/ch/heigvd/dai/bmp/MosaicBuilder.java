package ch.heigvd.dai.bmp;

import java.util.List;

/**
 * Construit une mosaique photo a partir d'une image cible et d'une liste de tuiles BMP.
 * Reprend la regle de decoupage (division entiere) et le calcul de couleur moyenne de PW1.
 */
public final class MosaicBuilder {

    private MosaicBuilder() {}

    /** Calcule la couleur moyenne RGB (R, V, B arrondis) d'une image entiere. */
    public static int[] averageColor(BmpImage image) {
        return averageColor(image, 0, 0, image.getWidth(), image.getHeight());
    }

    /** Construit une mosaique en calculant la couleur moyenne des tuiles a la volee. */
    public static BmpImage build(BmpImage target, List<BmpImage> tiles, int cols, int rows) {
        if (tiles == null || tiles.isEmpty()) throw new IllegalArgumentException("Tile list must not be empty.");

        int[][] tileAverages = new int[tiles.size()][];
        for (int i = 0; i < tiles.size(); i++) tileAverages[i] = averageColor(tiles.get(i));

        return build(target, tiles, tileAverages, cols, rows);
    }

    /**
     * Construit une mosaique en utilisant les couleurs moyennes deja precalculees
     * pour chaque tuile (une entree par tuile, dans le meme ordre que {@code tiles}).
     */
    public static BmpImage build(
            BmpImage target, List<BmpImage> tiles, int[][] tileAverages, int cols, int rows) {
        if (tiles == null || tiles.isEmpty()) throw new IllegalArgumentException("Tile list must not be empty.");

        if (tileAverages == null || tileAverages.length != tiles.size())
            throw new IllegalArgumentException("tileAverages length must match tiles size.");

        if (cols <= 0 || rows <= 0) throw new IllegalArgumentException("cols and rows must be positive.");


        int cellWidth = target.getWidth() / cols;
        int cellHeight = target.getHeight() / rows;
        if (cellWidth == 0 || cellHeight == 0)
            throw new IllegalArgumentException("Grid " + cols + "x" + rows + " is too large for a "
                                                + target.getWidth() + "x" + target.getHeight() + " image.");

        BmpImage[] resizedCache = new BmpImage[tiles.size()];

        BmpImage result = BmpImage.create(cols * cellWidth, rows * cellHeight);
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int x0 = col * cellWidth;
                int y0 = row * cellHeight;
                int[] cellAvg = averageColor(target, x0, y0, cellWidth, cellHeight);

                int bestIdx = findClosestTile(cellAvg, tileAverages);
                if (resizedCache[bestIdx] == null)
                    resizedCache[bestIdx] = resize(tiles.get(bestIdx), cellWidth, cellHeight);

                BmpImage chosen = resizedCache[bestIdx];
                for (int y = 0; y < cellHeight; y++) {
                    for (int x = 0; x < cellWidth; x++) {
                        int[] rgb = chosen.getPixel(x, y);
                        result.setPixel(x0 + x, y0 + y, rgb[0], rgb[1], rgb[2]);
                    }
                }
            }
        }
        return result;
    }

    private static int findClosestTile(int[] targetRgb, int[][] tileAverages) {
        int bestIdx = 0;
        long bestDist = Long.MAX_VALUE;
        for (int i = 0; i < tileAverages.length; i++) {
            long dr = targetRgb[0] - tileAverages[i][0];
            long dg = targetRgb[1] - tileAverages[i][1];
            long db = targetRgb[2] - tileAverages[i][2];
            long distSq = dr * dr + dg * dg + db * db;
            if (distSq < bestDist) {
                bestDist = distSq;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    /** Couleur moyenne (R, V, B arrondis) d'une sous-region [x0, y0) de taille w x h. */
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
        return new int[] { (int) Math.round((double) r / count),
                           (int) Math.round((double) g / count),
                           (int) Math.round((double) b / count) };
    }

    /** Redimensionnement nearest-neighbor en Java pur. */
    static BmpImage resize(BmpImage src, int targetWidth, int targetHeight) {
        BmpImage dst = BmpImage.create(targetWidth, targetHeight);
        int srcW = src.getWidth();
        int srcH = src.getHeight();
        for (int y = 0; y < targetHeight; y++) {
            int srcY = (int) ((long) y * srcH / targetHeight);
            for (int x = 0; x < targetWidth; x++) {
                int srcX = (int) ((long) x * srcW / targetWidth);
                int[] rgb = src.getPixel(srcX, srcY);
                dst.setPixel(x, y, rgb[0], rgb[1], rgb[2]);
            }
        }
        return dst;
    }
}