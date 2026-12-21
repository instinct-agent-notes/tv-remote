package com.sherook.tvremote.proto;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Minimal protobuf wire-format writer/reader.
 *
 * <p>The Android TV remote protocol only needs a handful of small messages, so this class
 * implements the wire format directly instead of pulling in the protobuf runtime. Every message
 * on both ports is length-delimited with a varint prefix (protobuf {@code writeDelimitedTo}).
 */
public final class Proto {
    public static final int WIRE_VARINT = 0;
    public static final int WIRE_FIXED64 = 1;
    public static final int WIRE_LENGTH = 2;
    public static final int WIRE_FIXED32 = 5;

    private static final int MAX_MESSAGE_BYTES = 4 * 1024 * 1024;

    private Proto() {
    }

    public static void writeVarint(OutputStream out, long value) throws IOException {
        long v = value;
        while ((v & ~0x7FL) != 0) {
            out.write((int) ((v & 0x7F) | 0x80));
            v >>>= 7;
        }
        out.write((int) v);
    }

    public static int varintSize(long value) {
        int size = 1;
        long v = value;
        while ((v & ~0x7FL) != 0) {
            size++;
            v >>>= 7;
        }
        return size;
    }

    public static long readVarint(InputStream in) throws IOException {
        long result = 0;
        int shift = 0;
        while (true) {
            int b = in.read();
            if (b < 0) {
                throw new EOFException("unexpected end of stream inside a varint");
            }
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
            if (shift > 63) {
                throw new IOException("varint is longer than 64 bits");
            }
        }
    }

    public static void writeTag(OutputStream out, int field, int wireType) throws IOException {
        writeVarint(out, ((long) field << 3) | (wireType & 0x7));
    }

    public static void writeInt(OutputStream out, int field, long value) throws IOException {
        writeTag(out, field, WIRE_VARINT);
        writeVarint(out, value);
    }

    public static void writeBool(OutputStream out, int field, boolean value) throws IOException {
        writeInt(out, field, value ? 1 : 0);
    }

    public static void writeBytes(OutputStream out, int field, byte[] value) throws IOException {
        writeTag(out, field, WIRE_LENGTH);
        writeVarint(out, value.length);
        out.write(value);
    }

    public static void writeString(OutputStream out, int field, String value) throws IOException {
        writeBytes(out, field, value.getBytes("UTF-8"));
    }

    public static void writeMessage(OutputStream out, int field, byte[] encodedMessage) throws IOException {
        writeBytes(out, field, encodedMessage);
    }

    /** Writes one varint-length-prefixed message and flushes it. */
    public static void writeDelimited(OutputStream out, byte[] message) throws IOException {
        writeVarint(out, message.length);
        out.write(message);
        out.flush();
    }

    /** Reads one varint-length-prefixed message, or null at a clean end of stream. */
    public static byte[] readDelimited(InputStream in) throws IOException {
        return readDelimited(in, null);
    }

    /**
     * Reads one length-delimited frame.
     *
     * @param progress when not null, progress[0] is set to true as soon as any byte of this frame
     *                 has been consumed, so a caller can tell a clean timeout from one that landed
     *                 in the middle of a message and left the stream out of step.
     */
    public static byte[] readDelimited(InputStream in, boolean[] progress) throws IOException {
        int first = in.read();
        if (first < 0) {
            return null;
        }
        if (progress != null) {
            progress[0] = true;
        }
        long length = 0;
        int shift = 0;
        int b = first;
        while ((b & 0x80) != 0) {
            length |= (long) (b & 0x7F) << shift;
            shift += 7;
            if (shift > 63) {
                throw new IOException("length prefix is longer than 64 bits");
            }
            b = in.read();
            if (b < 0) {
                throw new EOFException("stream ended inside a length prefix");
            }
        }
        length |= (long) (b & 0x7F) << shift;
        if (length < 0 || length > MAX_MESSAGE_BYTES) {
            throw new IOException("implausible message length " + length);
        }
        byte[] buffer = new byte[(int) length];
        int offset = 0;
        while (offset < buffer.length) {
            int read = in.read(buffer, offset, buffer.length - offset);
            if (read < 0) {
                throw new EOFException("stream ended inside a message body");
            }
            offset += read;
        }
        return buffer;
    }

    /** Convenience for building a nested message: runs the writer against a fresh buffer. */
    public interface Body {
        void writeTo(OutputStream out) throws IOException;
    }

    public static byte[] build(Body body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            body.writeTo(out);
        } catch (IOException e) {
            throw new IllegalStateException("in-memory write failed", e);
        }
        return out.toByteArray();
    }
}
