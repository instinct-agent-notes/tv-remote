package com.sherook.tvremote.net;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Tiny DER encoder: just enough ASN.1 to build a self-signed X.509 certificate. */
public final class Der {
    private Der() {
    }

    public static byte[] encode(int tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        writeLength(out, content.length);
        out.write(content, 0, content.length);
        return out.toByteArray();
    }

    private static void writeLength(ByteArrayOutputStream out, int length) {
        if (length < 0x80) {
            out.write(length);
            return;
        }
        int bytes = 0;
        int value = length;
        while (value > 0) {
            bytes++;
            value >>= 8;
        }
        out.write(0x80 | bytes);
        for (int i = bytes - 1; i >= 0; i--) {
            out.write((length >> (8 * i)) & 0xFF);
        }
    }

    public static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    public static byte[] sequence(byte[]... parts) {
        return encode(0x30, concat(parts));
    }

    public static byte[] set(byte[]... parts) {
        return encode(0x31, concat(parts));
    }

    /** Context-specific constructed tag, e.g. [0] and [3] inside a certificate. */
    public static byte[] explicit(int tagNumber, byte[] content) {
        return encode(0xA0 | tagNumber, content);
    }

    public static byte[] integer(BigInteger value) {
        return encode(0x02, value.toByteArray());
    }

    public static byte[] integer(long value) {
        return integer(BigInteger.valueOf(value));
    }

    public static byte[] oid(int... arcs) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(40 * arcs[0] + arcs[1]);
        for (int i = 2; i < arcs.length; i++) {
            int arc = arcs[i];
            if (arc < 0x80) {
                body.write(arc);
                continue;
            }
            byte[] stack = new byte[5];
            int count = 0;
            while (arc > 0) {
                stack[count++] = (byte) (arc & 0x7F);
                arc >>>= 7;
            }
            for (int j = count - 1; j >= 0; j--) {
                int b = stack[j] & 0xFF;
                body.write(j == 0 ? b : (b | 0x80));
            }
        }
        return encode(0x06, body.toByteArray());
    }

    public static byte[] utf8(String value) {
        return encode(0x0C, bytes(value));
    }

    public static byte[] ia5(String value) {
        return encode(0x16, bytes(value));
    }

    public static byte[] octetString(byte[] value) {
        return encode(0x04, value);
    }

    public static byte[] bitString(byte[] value) {
        byte[] body = new byte[value.length + 1];
        System.arraycopy(value, 0, body, 1, value.length);
        return encode(0x03, body);
    }

    public static byte[] bool(boolean value) {
        return encode(0x01, new byte[] {(byte) (value ? 0xFF : 0x00)});
    }

    public static byte[] nullValue() {
        return encode(0x05, new byte[0]);
    }

    public static byte[] utcTime(Date date) {
        SimpleDateFormat format = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return encode(0x17, bytes(format.format(date)));
    }

    private static byte[] bytes(String value) {
        try {
            return value.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
