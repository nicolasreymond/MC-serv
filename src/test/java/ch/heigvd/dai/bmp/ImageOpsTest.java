package ch.heigvd.dai.bmp;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ImageOpsTest {

    /** Image dont chaque pixel encode sa position : (x, y, 0). */
    private static BmpImage gradient(int width, int height) {
        BmpImage image = BmpImage.create(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setPixel(x, y, x, y, 0);
            }
        }
        return image;
    }

    @Test
    void mosaicFillsEachCellWithItsAverageColor() {
        // 4x2, grille 1x2 : cellule gauche x in {0,1} -> R moyen 0.5 arrondi a 1 ; Y moyen 0.5 -> 1
        BmpImage result = ImageOps.mosaic(gradient(4, 2), 1, 2);

        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertArrayEquals(new int[] {1, 1, 0}, result.getPixel(0, 0));
        assertArrayEquals(new int[] {1, 1, 0}, result.getPixel(1, 1));
        assertArrayEquals(new int[] {3, 1, 0}, result.getPixel(2, 0)); // (2+3)/2 = 2.5 -> 3
    }

    @Test
    void mosaicWithOneCellPerPixelKeepsTheImage() {
        BmpImage image = gradient(5, 3);
        BmpImage result = ImageOps.mosaic(image, 3, 5);
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 5; x++) {
                assertArrayEquals(image.getPixel(x, y), result.getPixel(x, y));
            }
        }
    }

    @Test
    void leftoverPixelsAreDroppedLikeMcCli() {
        // 10x7 en 2 lignes x 3 colonnes : cases de 3x3, il reste 1 px a droite et en bas
        BmpImage image = gradient(10, 7);

        BmpImage mosaic = ImageOps.mosaic(image, 2, 3);
        assertEquals(9, mosaic.getWidth());
        assertEquals(6, mosaic.getHeight());

        BmpImage[][] tiles = ImageOps.split(image, 2, 3);
        assertEquals(2, tiles.length);
        assertEquals(3, tiles[0].length);
        assertEquals(3, tiles[1][2].getWidth());
        assertEquals(3, tiles[1][2].getHeight());
    }

    @Test
    void splitTilesComeFromTheRightPlace() {
        BmpImage[][] tiles = ImageOps.split(gradient(6, 4), 2, 3);
        // tuile [1][2] : x de 4 a 5, y de 2 a 3 ; son pixel (0,0) est l'original (4,2)
        assertArrayEquals(new int[] {4, 2, 0}, tiles[1][2].getPixel(0, 0));
        assertArrayEquals(new int[] {5, 3, 0}, tiles[1][2].getPixel(1, 1));
        assertArrayEquals(new int[] {0, 0, 0}, tiles[0][0].getPixel(0, 0));
    }

    @Test
    void gridMustLeaveAtLeastOnePixelPerCell() {
        BmpImage image = gradient(4, 3);
        assertTrue(ImageOps.isValidGrid(image, 3, 4));
        assertFalse(ImageOps.isValidGrid(image, 4, 4));
        assertFalse(ImageOps.isValidGrid(image, 3, 5));
        assertFalse(ImageOps.isValidGrid(image, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> ImageOps.mosaic(image, 4, 1));
        assertThrows(IllegalArgumentException.class, () -> ImageOps.split(image, 1, -2));
    }
}
