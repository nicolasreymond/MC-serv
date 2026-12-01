package ch.heigvd.dai.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import ch.heigvd.dai.bank.TileBank;
import ch.heigvd.dai.bmp.BmpImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ProtocolHandlerTest {

    private static byte[] solidBmp(int width, int height, int r, int g, int b) throws IOException {
        BmpImage img = BmpImage.create(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                img.setPixel(x, y, r, g, b);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        img.writeTo(out);
        return out.toByteArray();
    }

    private static byte[] runSession(TileBank bank, byte[] clientBytes) throws IOException {
        ByteArrayInputStream in = new ByteArrayInputStream(clientBytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new ProtocolHandler(bank).handle(in, out);
        return out.toByteArray();
    }

    private static byte[] concat(Object... parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Object part : parts) {
            if (part instanceof String s) {
                out.write(s.getBytes(StandardCharsets.UTF_8));
            } else if (part instanceof byte[] b) {
                out.write(b);
            }
        }
        return out.toByteArray();
    }

    @Test
    void unknownAndMalformedCommandsReturnError8() throws IOException {
        TileBank bank = new TileBank();
        byte[] response = runSession(bank, "HELLO\nLIST extra\nDOWNLOAD\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("ERROR 8\nERROR 8\nERROR 8\n", new String(response, StandardCharsets.UTF_8));
    }

    @Test
    void oversizedPayloadReturnsError5AndStopsSession() throws IOException {
        TileBank bank = new TileBank();
        byte[] input = "UPLOAD huge 20000001\nLIST\n".getBytes(StandardCharsets.UTF_8);
        assertEquals("ERROR 5\n", new String(runSession(bank, input), StandardCharsets.UTF_8));

        // Verifie aussi le cas > Integer.MAX_VALUE (parsePositiveLong)
        byte[] huge = "UPLOAD huge 3000000000\nLIST\n".getBytes(StandardCharsets.UTF_8);
        assertEquals("ERROR 5\n", new String(runSession(bank, huge), StandardCharsets.UTF_8));
    }

    @Test
    void forbiddenTileNameReturnsError6AndKeepsStreamSynchronized() throws IOException {
        TileBank bank = new TileBank();
        byte[] bmp = solidBmp(2, 2, 10, 20, 30);

        byte[] input = concat(
                "UPLOAD bad.bmp " + bmp.length + "\n", bmp,
                "UPLOAD a/b " + bmp.length + "\n", bmp,
                "LIST\n"
        );

        String response = new String(runSession(bank, input), StandardCharsets.UTF_8);
        assertEquals("ERROR 6\nERROR 6\nOK 0\n", response);
    }

    @Test
    void invalidGridReturnsError7() throws IOException {
        TileBank bank = new TileBank();
        byte[] image = solidBmp(4, 3, 255, 0, 0);

        byte[] input = concat(
                "UPLOAD red " + image.length + "\n", image,
                "MOSAIC red 0 2\n",     // rows <= 0
                "MOSAIC red 4 2\n",     // 4 lignes pour 3 pixels de haut
                "SPLIT red 2 5\n",      // 5 colonnes pour 4 pixels de large
                "SPLIT red -1 1\n",
                "LIST\n"
        );

        String response = new String(runSession(bank, input), StandardCharsets.UTF_8);
        assertEquals("OK\nERROR 7\nERROR 7\nERROR 7\nERROR 7\nOK 1\nred 4x3\n", response);
    }

    @Test
    void splitRefusesTooManyTiles() throws IOException {
        TileBank bank = new TileBank();
        byte[] image = solidBmp(40, 40, 1, 2, 3);
        byte[] input = concat("UPLOAD big " + image.length + "\n", image, "SPLIT big 33 32\n");
        // 33 x 32 = 1056 > MAX_SPLIT_TILES (1024)
        assertEquals("OK\nERROR 7\n", new String(runSession(bank, input), StandardCharsets.UTF_8));
    }

    @Test
    void mosaicAndSplitMalformedOrUnknownImage() throws IOException {
        TileBank bank = new TileBank();
        byte[] input = ("MOSAIC ghost 2 2\nSPLIT ghost 2 2\nMOSAIC ghost 2\nSPLIT ghost x 2\n")
                .getBytes(StandardCharsets.UTF_8);
        assertEquals("ERROR 2\nERROR 2\nERROR 8\nERROR 8\n",
                new String(runSession(bank, input), StandardCharsets.UTF_8));
    }

    @Test
    void listOnEmptyBankReturnsOk0() throws IOException {
        TileBank bank = new TileBank();
        byte[] response = runSession(bank, "LIST\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("OK 0\n", new String(response, StandardCharsets.UTF_8));
    }

    @Test
    void uploadListDownloadAndRemoveSucceedInSameSession() throws IOException {
        TileBank bank = new TileBank();
        byte[] redBmp = solidBmp(4, 3, 255, 0, 0);

        byte[] input = concat(
                "UPLOAD red " + redBmp.length + "\n", redBmp,
                "LIST\n",
                "DOWNLOAD red\n",
                "REMOVE red\n",
                "LIST\n"
        );

        byte[] rawOut = runSession(bank, input);
        ByteArrayInputStream respIn = new ByteArrayInputStream(rawOut);

        assertEquals("OK", FrameIO.readLine(respIn));
        assertEquals("OK 1", FrameIO.readLine(respIn));
        assertEquals("red 4x3", FrameIO.readLine(respIn));
        assertEquals("OK " + redBmp.length, FrameIO.readLine(respIn));
        assertArrayEquals(redBmp, FrameIO.readExactBytes(respIn, redBmp.length));
        assertEquals("OK", FrameIO.readLine(respIn));
        assertEquals("OK 0", FrameIO.readLine(respIn));
    }

    @Test
    void duplicateUploadReturnsError1AndKeepsStreamSynchronized() throws IOException {
        TileBank bank = new TileBank();
        byte[] bmp1 = solidBmp(2, 2, 10, 20, 30);
        byte[] bmp2 = solidBmp(2, 2, 40, 50, 60);

        byte[] input = concat(
                "UPLOAD forest " + bmp1.length + "\n", bmp1,
                "UPLOAD forest " + bmp2.length + "\n", bmp2,
                "LIST\n"
        );

        String response = new String(runSession(bank, input), StandardCharsets.UTF_8);
        assertEquals("OK\nERROR 1\nOK 1\nforest 2x2\n", response);
    }

    @Test
    void invalidBmpPayloadReturnsError3() throws IOException {
        TileBank bank = new TileBank();
        byte[] garbage = "NOT_A_BMP_FILE".getBytes(StandardCharsets.UTF_8);

        byte[] input = concat(
                "UPLOAD bad " + garbage.length + "\n", garbage,
                "LIST\n"
        );

        String response = new String(runSession(bank, input), StandardCharsets.UTF_8);
        assertEquals("ERROR 3\nOK 0\n", response);
    }

    @Test
    void downloadAndRemoveUnknownTileReturnError2() throws IOException {
        TileBank bank = new TileBank();
        byte[] response = runSession(bank, "DOWNLOAD ghost\nREMOVE ghost\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("ERROR 2\nERROR 2\n", new String(response, StandardCharsets.UTF_8));
    }

    /** Image 4x2 : moitie gauche (r1,g1,b1), moitie droite (r2,g2,b2). */
    private static byte[] twoColorBmp(int r1, int g1, int b1, int r2, int g2, int b2) throws IOException {
        BmpImage img = BmpImage.create(4, 2);
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 2; x++) img.setPixel(x, y, r1, g1, b1);
            for (int x = 2; x < 4; x++) img.setPixel(x, y, r2, g2, b2);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        img.writeTo(out);
        return out.toByteArray();
    }

    @Test
    void mosaicReturnsPixelArtOfStoredImage() throws IOException {
        TileBank bank = new TileBank();
        // Gauche : 2 colonnes rouge (200) et rouge (100) -> moyenne 150 ; droite bleue
        BmpImage img = BmpImage.create(4, 2);
        for (int y = 0; y < 2; y++) {
            img.setPixel(0, y, 200, 0, 0);
            img.setPixel(1, y, 100, 0, 0);
            img.setPixel(2, y, 0, 0, 255);
            img.setPixel(3, y, 0, 0, 255);
        }
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        img.writeTo(raw);
        byte[] bytes = raw.toByteArray();

        byte[] input = concat("UPLOAD photo " + bytes.length + "\n", bytes, "MOSAIC photo 1 2\n", "LIST\n");

        ByteArrayInputStream respIn = new ByteArrayInputStream(runSession(bank, input));
        assertEquals("OK", FrameIO.readLine(respIn));
        String header = FrameIO.readLine(respIn);
        byte[] mosaicBytes = FrameIO.readExactBytes(respIn, Integer.parseInt(header.substring("OK ".length())));
        BmpImage result = BmpImage.readFrom(new ByteArrayInputStream(mosaicBytes));

        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertArrayEquals(new int[] {150, 0, 0}, result.getPixel(0, 0));
        assertArrayEquals(new int[] {150, 0, 0}, result.getPixel(1, 1));
        assertArrayEquals(new int[] {0, 0, 255}, result.getPixel(3, 0));
        // L'image stockee n'est pas modifiee
        assertEquals("OK 1", FrameIO.readLine(respIn));
        assertEquals("photo 4x2", FrameIO.readLine(respIn));
    }

    @Test
    void splitReturnsEveryTileWithItsPosition() throws IOException {
        TileBank bank = new TileBank();
        byte[] bytes = twoColorBmp(255, 0, 0, 0, 0, 255);

        byte[] input = concat("UPLOAD flag " + bytes.length + "\n", bytes, "SPLIT flag 1 2\n", "LIST\n");

        ByteArrayInputStream respIn = new ByteArrayInputStream(runSession(bank, input));
        assertEquals("OK", FrameIO.readLine(respIn));
        assertEquals("OK 2", FrameIO.readLine(respIn));

        String[] first = FrameIO.readLine(respIn).split(" ");
        assertEquals("0", first[0]);
        assertEquals("0", first[1]);
        BmpImage left = BmpImage.readFrom(new ByteArrayInputStream(
                FrameIO.readExactBytes(respIn, Integer.parseInt(first[2]))));

        String[] second = FrameIO.readLine(respIn).split(" ");
        assertEquals("0", second[0]);
        assertEquals("1", second[1]);
        BmpImage right = BmpImage.readFrom(new ByteArrayInputStream(
                FrameIO.readExactBytes(respIn, Integer.parseInt(second[2]))));

        assertEquals(2, left.getWidth());
        assertEquals(2, left.getHeight());
        assertArrayEquals(new int[] {255, 0, 0}, left.getPixel(1, 1));
        assertArrayEquals(new int[] {0, 0, 255}, right.getPixel(0, 0));
        // Flux toujours synchronise apres les payloads
        assertEquals("OK 1", FrameIO.readLine(respIn));
    }
}
