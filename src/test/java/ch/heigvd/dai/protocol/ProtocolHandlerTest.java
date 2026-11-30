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
        byte[] huge = "MOSAIC 2 2 3000000000\nLIST\n".getBytes(StandardCharsets.UTF_8);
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
    void invalidMosaicGridReturnsError7AndKeepsStreamSynchronized() throws IOException {
        TileBank bank = new TileBank();
        byte[] tile = solidBmp(2, 2, 255, 0, 0);
        byte[] target = solidBmp(4, 4, 100, 100, 100);

        byte[] input = concat(
                "UPLOAD red " + tile.length + "\n", tile,
                "MOSAIC 0 2 " + target.length + "\n", target,
                "MOSAIC 10 2 " + target.length + "\n", target,
                "LIST\n"
        );

        String response = new String(runSession(bank, input), StandardCharsets.UTF_8);
        assertEquals("OK\nERROR 7\nERROR 7\nOK 1\nred 2x2\n", response);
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

    @Test
    void mosaicOnEmptyBankReturnsError4AndKeepsStreamSynchronized() throws IOException {
        TileBank bank = new TileBank();
        byte[] target = solidBmp(4, 4, 100, 100, 100);

        byte[] input = concat(
                "MOSAIC 2 2 " + target.length + "\n", target,
                "LIST\n"
        );

        String response = new String(runSession(bank, input), StandardCharsets.UTF_8);
        assertEquals("ERROR 4\nOK 0\n", response);
    }

    @Test
    void mosaicPicksClosestTilesByAverageColor() throws IOException {
        TileBank bank = new TileBank();
        byte[] redTile = solidBmp(2, 2, 255, 0, 0);
        byte[] blueTile = solidBmp(2, 2, 0, 0, 255);

        // Image cible 4x2 : moitie gauche rouge fonce, moitie droite bleu fonce
        BmpImage target = BmpImage.create(4, 2);
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 2; x++) {
                target.setPixel(x, y, 200, 10, 10);
            }
            for (int x = 2; x < 4; x++) {
                target.setPixel(x, y, 10, 10, 200);
            }
        }
        ByteArrayOutputStream targetOut = new ByteArrayOutputStream();
        target.writeTo(targetOut);
        byte[] targetBytes = targetOut.toByteArray();

        byte[] input = concat(
                "UPLOAD red " + redTile.length + "\n", redTile,
                "UPLOAD blue " + blueTile.length + "\n", blueTile,
                "MOSAIC 2 1 " + targetBytes.length + "\n", targetBytes
        );

        ByteArrayInputStream respIn = new ByteArrayInputStream(runSession(bank, input));
        assertEquals("OK", FrameIO.readLine(respIn));
        assertEquals("OK", FrameIO.readLine(respIn));

        String mosaicHeader = FrameIO.readLine(respIn);
        int mosaicSize = Integer.parseInt(mosaicHeader.substring("OK ".length()));
        byte[] mosaicBytes = FrameIO.readExactBytes(respIn, mosaicSize);

        BmpImage result = BmpImage.readFrom(new ByteArrayInputStream(mosaicBytes));
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertArrayEquals(new int[] {255, 0, 0}, result.getPixel(0, 0));
        assertArrayEquals(new int[] {0, 0, 255}, result.getPixel(3, 1));
    }
}