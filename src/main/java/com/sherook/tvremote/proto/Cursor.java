package com.sherook.tvremote.proto;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;

/** Reads protobuf fields out of one message body, in wire order. */
public final class Cursor {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final byte[] buffer;
    private int position;
    private int lastField;
    private int lastWireType;

    public Cursor(byte[] buffer) {
        this.buffer = buffer;
    }

    public boolean hasMore() {
        return position < buffer.length;
    }

    /** Reads the next tag and returns its field number. */
    public int nextField() throws IOException {
        long tag = readVarint();
        lastField = (int) (tag >>> 3);
        lastWireType = (int) (tag & 0x7);
        if (lastField <= 0) {
            throw new IOException("invalid field number " + lastField);
        }
        return lastField;
    }

    public int field() {
        return lastField;
    }

    public int wireType() {
        return lastWireType;
    }

    public long readVarint() throws IOException {
        long result = 0;
        int shift = 0;
        while (true) {
            if (position >= buffer.length) {
                throw new IOException("truncated varint");
            }
            int b = buffer[position++] & 0xFF;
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

    public int readInt() throws IOException {
        return (int) readVarint();
    }

    public boolean readBool() throws IOException {
        return readVarint() != 0;
    }

    public byte[] readBytes() throws IOException {
        int length = (int) readVarint();
        if (length < 0 || position + length > buffer.length) {
            throw new IOException("truncated length-delimited field");
        }
        byte[] out = new byte[length];
        System.arraycopy(buffer, position, out, 0, length);
        position += length;
        return out;
    }

    public String readString() throws IOException {
        return new String(readBytes(), UTF8);
    }

    public Cursor readMessage() throws IOException {
        return new Cursor(readBytes());
    }

    public void skip() throws IOException {
        switch (lastWireType) {
            case Proto.WIRE_VARINT:
                readVarint();
                break;
            case Proto.WIRE_FIXED64:
                skipBytes(8);
                break;
            case Proto.WIRE_LENGTH:
                skipBytes((int) readVarint());
                break;
            case Proto.WIRE_FIXED32:
                skipBytes(4);
                break;
            default:
                throw new IOException("unsupported wire type " + lastWireType);
        }
    }

    private void skipBytes(int count) throws IOException {
        if (count < 0 || position + count > buffer.length) {
            throw new IOException("truncated field");
        }
        position += count;
    }

    /** Reads a message body that may be delivered in pieces; used for tests and framing. */
    public static byte[] readDelimited(byte[] data, int[] offset) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int i = offset[0];
        long length = 0;
        int shift = 0;
        while (true) {
            if (i >= data.length) {
                throw new IOException("truncated length prefix");
            }
            int b = data[i++] & 0xFF;
            length |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                break;
            }
            shift += 7;
        }
        out.write(data, i, (int) length);
        offset[0] = i + (int) length;
        return out.toByteArray();
    }
}
