package ch.heigvd.dai.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ServerReplyTest {

    @Test
    void parsesSimpleOk() {
        ServerReply reply = ServerReply.parse("OK");
        assertEquals(ServerReply.Status.OK, reply.status());
        assertEquals(0, reply.args().length);
    }

    @Test
    void parsesOkWithCount() {
        ServerReply reply = ServerReply.parse("OK 2");
        assertEquals(ServerReply.Status.OK, reply.status());
        assertEquals(2, reply.firstArgAsInt());
    }

    @Test
    void parsesOkWithSize() {
        ServerReply reply = ServerReply.parse("OK 352000");
        assertEquals(ServerReply.Status.OK, reply.status());
        assertEquals(352000, reply.firstArgAsInt());
    }

    @Test
    void parsesError() {
        ServerReply reply = ServerReply.parse("ERROR 1");
        assertEquals(ServerReply.Status.ERROR, reply.status());
        assertEquals(ErrorCode.NAME_TAKEN, reply.errorCode());
        assertArrayEquals(new String[] {"1"}, reply.args());
    }

    @Test
    void unknownErrorCodeIsMalformed() {
        ServerReply reply = ServerReply.parse("ERROR 99");
        assertEquals(ServerReply.Status.MALFORMED, reply.status());
    }

    @Test
    void errorWithoutCodeIsMalformed() {
        ServerReply reply = ServerReply.parse("ERROR");
        assertEquals(ServerReply.Status.MALFORMED, reply.status());
    }

    @Test
    void errorWithNonNumericCodeIsMalformed() {
        ServerReply reply = ServerReply.parse("ERROR abc");
        assertEquals(ServerReply.Status.MALFORMED, reply.status());
    }

    @Test
    void neitherOkNorErrorIsMalformed() {
        ServerReply reply = ServerReply.parse("FOO bar");
        assertEquals(ServerReply.Status.MALFORMED, reply.status());
    }

    @Test
    void blankOrNullLineIsMalformed() {
        assertEquals(ServerReply.Status.MALFORMED, ServerReply.parse("").status());
        assertEquals(ServerReply.Status.MALFORMED, ServerReply.parse("   ").status());
        assertEquals(ServerReply.Status.MALFORMED, ServerReply.parse(null).status());
    }
}
