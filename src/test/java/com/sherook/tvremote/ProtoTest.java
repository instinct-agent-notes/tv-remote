package com.sherook.tvremote;

import com.sherook.tvremote.proto.Cursor;
import com.sherook.tvremote.proto.Proto;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ProtoTest {
    @Test
    public void varintRoundTrips() throws Exception {
        long[] values = {0, 1, 2, 127, 128, 129, 300, 16383, 16384, 1L << 31, (1L << 62)};
        for (long value : values) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Proto.writeVarint(out, value);
            byte[] encoded = out.toByteArray();
            assertEquals("size for " + value, encoded.length, Proto.varintSize(value));
            long decoded = Proto.readVarint(new ByteArrayInputStream(encoded));
            assertEquals("round trip for " + value, value, decoded);
        }
    }

    @Test
    public void knownVarintEncoding() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Proto.writeVarint(out, 300);
        assertArrayEquals(new byte[] {(byte) 0xAC, (byte) 0x02}, out.toByteArray());
    }

    @Test
    public void delimitedFramesSplitCorrectly() throws Exception {
        byte[] first = {1, 2, 3};
        byte[] second = new byte[200];
        second[199] = 9;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Proto.writeDelimited(out, first);
        Proto.writeDelimited(out, second);
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        assertArrayEquals(first, Proto.readDelimited(in));
        assertArrayEquals(second, Proto.readDelimited(in));
        assertNull("clean end of stream", Proto.readDelimited(in));
    }

    @Test
    public void truncatedFrameIsAnError() throws Exception {
        byte[] frame = {10, 1, 2, 3};
        try {
            Proto.readDelimited(new ByteArrayInputStream(frame));
            fail("expected EOF");
        } catch (EOFException expected) {
            assertTrue(expected.getMessage().contains("inside a message body"));
        }
    }

    @Test
    public void cursorReadsNestedMessage() throws Exception {
        byte[] inner = Proto.build(out -> {
            Proto.writeInt(out, 1, 19);
            Proto.writeString(out, 2, "hello");
        });
        byte[] outer = Proto.build(out -> Proto.writeMessage(out, 10, inner));
        Cursor cursor = new Cursor(outer);
        assertEquals(10, cursor.nextField());
        Cursor nested = cursor.readMessage();
        assertEquals(1, nested.nextField());
        assertEquals(19, nested.readInt());
        assertEquals(2, nested.nextField());
        assertEquals("hello", nested.readString());
        assertTrue(!nested.hasMore());
    }

    @Test
    public void cursorSkipsUnknownFields() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Proto.writeInt(out, 1, 5);
        Proto.writeBytes(out, 2, new byte[] {7, 7, 7});
        Proto.writeString(out, 3, "skip me");
        Proto.writeInt(out, 4, 42);
        Cursor cursor = new Cursor(out.toByteArray());
        assertEquals(1, cursor.nextField());
        assertEquals(5, cursor.readInt());
        assertEquals(2, cursor.nextField());
        cursor.skip();
        assertEquals(3, cursor.nextField());
        cursor.skip();
        assertEquals(4, cursor.nextField());
        assertEquals(42, cursor.readInt());
    }

    @Test
    public void implausibleLengthIsRejected() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Proto.writeVarint(out, 100_000_000L);
        try {
            Proto.readDelimited(new ByteArrayInputStream(out.toByteArray()));
            fail("expected IOException");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("implausible"));
        }
    }
}
