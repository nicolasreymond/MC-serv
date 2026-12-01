package ch.heigvd.dai.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.heigvd.dai.network.TileClient.TileInfo;
import ch.heigvd.dai.protocol.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Rejoue des reponses serveur fixes et verifie ce que le client envoie. */
class TileClientTest {

    private final ByteArrayOutputStream sent = new ByteArrayOutputStream();

    private TileClient clientReplying(byte[] serverBytes) {
        return new TileClient(new ByteArrayInputStream(serverBytes), sent);
    }

    private TileClient clientReplying(String serverText) {
        return clientReplying(serverText.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            result.writeBytes(part);
        }
        return result.toByteArray();
    }

    /** Payload binaire contenant volontairement des '\n' et des octets > 127. */
    private static final byte[] BMP = {'B', 'M', '\n', 0, (byte) 0xFF, '\n', 42};

    @Test
    void listParsesTiles() throws IOException {
        TileClient client = clientReplying("OK 2\nforest 400x300\nabstract 64x64\n");

        List<TileInfo> tiles = client.list();

        assertEquals("LIST\n", sent.toString(StandardCharsets.UTF_8));
        assertEquals(List.of(new TileInfo("forest", 400, 300), new TileInfo("abstract", 64, 64)),
                tiles);
    }

    @Test
    void listEmptyBank() throws IOException {
        assertEquals(List.of(), clientReplying("OK 0\n").list());
    }

    @Test
    void listRejectsMalformedEntry() {
        TileClient client = clientReplying("OK 1\nforest big\n");
        assertThrows(IOException.class, client::list);
    }

    @Test
    void uploadSendsLineThenPayload() throws IOException {
        TileClient client = clientReplying("OK\n");

        client.upload("forest", BMP);

        byte[] expected = concat("UPLOAD forest 7\n".getBytes(StandardCharsets.UTF_8), BMP);
        assertArrayEquals(expected, sent.toByteArray());
    }

    @Test
    void uploadDuplicateThrowsNameTaken() {
        TileClient client = clientReplying("ERROR 1\n");
        ServerErrorException e =
                assertThrows(ServerErrorException.class, () -> client.upload("forest", BMP));
        assertEquals(ErrorCode.NAME_TAKEN, e.errorCode());
    }

    @Test
    void uploadRejectsNameWithSpaceWithoutSending() {
        TileClient client = clientReplying("");
        assertThrows(IllegalArgumentException.class, () -> client.upload("my tile", BMP));
        assertEquals(0, sent.size());
    }

    @Test
    void uploadRejectsForbiddenNamesWithoutSending() {
        TileClient client = clientReplying("");
        for (String name : new String[] {"forest.bmp", "a/b", "a\\b", ""}) {
            assertThrows(IllegalArgumentException.class, () -> client.upload(name, BMP), name);
        }
        assertEquals(0, sent.size());
    }

    @Test
    void uploadAcceptsHyphensAndUnderscores() throws IOException {
        clientReplying("OK\n").upload("dark-forest_2", BMP);
    }

    @Test
    void tooLargePayloadIsRejectedWithoutSending() {
        TileClient client = clientReplying("");
        byte[] big = new byte[TileClient.MAX_PAYLOAD_BYTES + 1];
        assertThrows(IllegalArgumentException.class, () -> client.upload("big", big));
        assertEquals(0, sent.size());
    }

    @Test
    void invalidGridThrowsInvalidGrid() {
        TileClient client = clientReplying("ERROR 7\n");
        ServerErrorException e =
                assertThrows(ServerErrorException.class, () -> client.mosaic("forest", 5000, 5000));
        assertEquals(ErrorCode.INVALID_GRID, e.errorCode());
    }

    @Test
    void downloadReadsExactPayload() throws IOException {
        TileClient client = clientReplying(concat("OK 7\n".getBytes(StandardCharsets.UTF_8), BMP));

        assertArrayEquals(BMP, client.download("forest"));
        assertEquals("DOWNLOAD forest\n", sent.toString(StandardCharsets.UTF_8));
    }

    @Test
    void downloadUnknownThrowsNotFound() {
        TileClient client = clientReplying("ERROR 2\n");
        ServerErrorException e =
                assertThrows(ServerErrorException.class, () -> client.download("unicorn"));
        assertEquals(ErrorCode.NOT_FOUND, e.errorCode());
    }

    @Test
    void downloadTruncatedPayloadThrowsEof() {
        TileClient client = clientReplying("OK 100\nBM");
        assertThrows(EOFException.class, () -> client.download("forest"));
    }

    @Test
    void removeSendsCommand() throws IOException {
        TileClient client = clientReplying("OK\n");
        client.remove("forest");
        assertEquals("REMOVE forest\n", sent.toString(StandardCharsets.UTF_8));
    }

    @Test
    void mosaicSendsNameAndGridAndReadsResult() throws IOException {
        byte[] result = {'B', 'M', 1, 2, 3};
        TileClient client = clientReplying(concat("OK 5\n".getBytes(StandardCharsets.UTF_8), result));

        assertArrayEquals(result, client.mosaic("forest", 32, 48));
        assertEquals("MOSAIC forest 32 48\n", sent.toString(StandardCharsets.UTF_8));
    }

    @Test
    void mosaicUnknownImageThrowsNotFound() {
        TileClient client = clientReplying("ERROR 2\n");
        ServerErrorException e =
                assertThrows(ServerErrorException.class, () -> client.mosaic("unicorn", 2, 2));
        assertEquals(ErrorCode.NOT_FOUND, e.errorCode());
    }

    @Test
    void mosaicAndSplitRejectBadInputWithoutSending() {
        TileClient client = clientReplying("");
        assertThrows(IllegalArgumentException.class, () -> client.mosaic("forest", 0, 3));
        assertThrows(IllegalArgumentException.class, () -> client.split("forest", 2, -1));
        assertThrows(IllegalArgumentException.class, () -> client.mosaic("a.b", 2, 2));
        assertEquals(0, sent.size());
    }

    @Test
    void splitReadsAllTilesWithTheirPosition() throws IOException {
        byte[] reply = concat(
                "OK 2\n0 0 3\n".getBytes(StandardCharsets.UTF_8), new byte[] {'B', 'M', '\n'},
                "0 1 2\n".getBytes(StandardCharsets.UTF_8), new byte[] {'B', 'M'});
        TileClient client = clientReplying(reply);

        List<TileClient.SplitTile> tiles = client.split("forest", 1, 2);

        assertEquals("SPLIT forest 1 2\n", sent.toString(StandardCharsets.UTF_8));
        assertEquals(2, tiles.size());
        assertEquals(0, tiles.get(1).row());
        assertEquals(1, tiles.get(1).col());
        assertArrayEquals(new byte[] {'B', 'M', '\n'}, tiles.get(0).data());
        assertArrayEquals(new byte[] {'B', 'M'}, tiles.get(1).data());
    }

    @Test
    void splitRejectsInconsistentReplies() {
        assertThrows(IOException.class, () -> clientReplying("OK 5\n").split("forest", 1, 2));
        assertThrows(IOException.class, () -> clientReplying("OK 1\n3 0 2\nBM").split("forest", 1, 2));
        assertThrows(EOFException.class, () -> clientReplying("OK 1\n0 0 9\nBM").split("forest", 1, 2));
    }

    @Test
    void connectionClosedThrowsEof() {
        TileClient client = clientReplying("");
        assertThrows(EOFException.class, client::list);
    }

    @Test
    void malformedReplyThrowsIoException() {
        TileClient client = clientReplying("HELLO\n");
        IOException e = assertThrows(IOException.class, () -> client.remove("forest"));
        assertTrue(e.getMessage().contains("HELLO"));
    }

    @Test
    void acceptsCrLfLineEndings() throws IOException {
        assertEquals(List.of(new TileInfo("forest", 1, 1)),
                clientReplying("OK 1\r\nforest 1x1\r\n").list());
    }

    @Test
    void severalCommandsOnSameConnection() throws IOException {
        TileClient client = clientReplying("OK\nOK 1\nforest 2x2\nOK\n");
        client.upload("forest", BMP);
        assertEquals(1, client.list().size());
        client.remove("forest");
    }
}
