package com.sherook.tvremote.proto;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Messages of the "Polo" pairing protocol (TV port 6467).
 *
 * <p>Field numbers come from polo.proto, the schema Google publishes for the Google TV pairing
 * protocol. Each frame is an OuterMessage carrying the protocol version, a status, and at most one
 * payload field.
 */
public final class PairingMessages {
    public static final int PROTOCOL_VERSION = 2;

    public static final int STATUS_OK = 200;
    public static final int STATUS_ERROR = 400;
    public static final int STATUS_BAD_CONFIGURATION = 401;
    public static final int STATUS_BAD_SECRET = 402;

    public static final int F_PROTOCOL_VERSION = 1;
    public static final int F_STATUS = 2;
    public static final int F_PAIRING_REQUEST = 10;
    public static final int F_PAIRING_REQUEST_ACK = 11;
    public static final int F_OPTIONS = 20;
    public static final int F_CONFIGURATION = 30;
    public static final int F_CONFIGURATION_ACK = 31;
    public static final int F_SECRET = 40;
    public static final int F_SECRET_ACK = 41;

    public static final int ENCODING_HEXADECIMAL = 3;
    public static final int ROLE_INPUT = 1;
    public static final int SYMBOL_LENGTH = 6;
    public static final String SERVICE_NAME = "atvremote";

    public enum Kind {
        PAIRING_REQUEST_ACK,
        OPTIONS,
        CONFIGURATION_ACK,
        SECRET_ACK,
        UNKNOWN
    }

    /** One decoded OuterMessage. */
    public static final class Parsed {
        public final int protocolVersion;
        public final int status;
        public final Kind kind;
        public final String serverName;
        public final byte[] secretAck;

        Parsed(int protocolVersion, int status, Kind kind, String serverName, byte[] secretAck) {
            this.protocolVersion = protocolVersion;
            this.status = status;
            this.kind = kind;
            this.serverName = serverName;
            this.secretAck = secretAck;
        }

        public boolean isOk() {
            return status == STATUS_OK;
        }
    }

    private PairingMessages() {
    }

    private static byte[] wrap(Proto.Body payload, int payloadField) {
        return Proto.build(out -> {
            Proto.writeInt(out, F_PROTOCOL_VERSION, PROTOCOL_VERSION);
            Proto.writeInt(out, F_STATUS, STATUS_OK);
            if (payload != null) {
                Proto.writeMessage(out, payloadField, Proto.build(payload));
            }
        });
    }

    /** OuterMessage{pairing_request{service_name, client_name}}. */
    public static byte[] pairingRequest(String clientName) {
        byte[] request = Proto.build(out -> {
            Proto.writeString(out, 1, SERVICE_NAME);
            if (clientName != null && clientName.length() > 0) {
                Proto.writeString(out, 2, clientName);
            }
        });
        return Proto.build(out -> {
            Proto.writeInt(out, F_PROTOCOL_VERSION, PROTOCOL_VERSION);
            Proto.writeInt(out, F_STATUS, STATUS_OK);
            Proto.writeMessage(out, F_PAIRING_REQUEST, request);
        });
    }

    /** OuterMessage{options{input_encodings{HEXADECIMAL, 6}, preferred_role = INPUT}}. */
    public static byte[] options() {
        byte[] encoding = Proto.build(out -> {
            Proto.writeInt(out, 1, ENCODING_HEXADECIMAL);
            Proto.writeInt(out, 2, SYMBOL_LENGTH);
        });
        byte[] options = Proto.build(out -> {
            Proto.writeMessage(out, 1, encoding);
            Proto.writeInt(out, 3, ROLE_INPUT);
        });
        return Proto.build(out -> {
            Proto.writeInt(out, F_PROTOCOL_VERSION, PROTOCOL_VERSION);
            Proto.writeInt(out, F_STATUS, STATUS_OK);
            Proto.writeMessage(out, F_OPTIONS, options);
        });
    }

    /** OuterMessage{configuration{encoding{HEXADECIMAL, 6}, client_role = INPUT}}. */
    public static byte[] configuration() {
        byte[] encoding = Proto.build(out -> {
            Proto.writeInt(out, 1, ENCODING_HEXADECIMAL);
            Proto.writeInt(out, 2, SYMBOL_LENGTH);
        });
        byte[] configuration = Proto.build(out -> {
            Proto.writeMessage(out, 1, encoding);
            Proto.writeInt(out, 2, ROLE_INPUT);
        });
        return Proto.build(out -> {
            Proto.writeInt(out, F_PROTOCOL_VERSION, PROTOCOL_VERSION);
            Proto.writeInt(out, F_STATUS, STATUS_OK);
            Proto.writeMessage(out, F_CONFIGURATION, configuration);
        });
    }

    /** OuterMessage{secret{hash}}. */
    public static byte[] secret(byte[] hash) {
        byte[] secret = Proto.build(out -> Proto.writeBytes(out, 1, hash));
        return Proto.build(out -> {
            Proto.writeInt(out, F_PROTOCOL_VERSION, PROTOCOL_VERSION);
            Proto.writeInt(out, F_STATUS, STATUS_OK);
            Proto.writeMessage(out, F_SECRET, secret);
        });
    }

    public static Parsed parse(byte[] message) throws IOException {
        Cursor cursor = new Cursor(message);
        int version = 0;
        int status = 0;
        Kind kind = Kind.UNKNOWN;
        String serverName = null;
        byte[] secretAck = null;
        while (cursor.hasMore()) {
            int field = cursor.nextField();
            switch (field) {
                case F_PROTOCOL_VERSION:
                    version = cursor.readInt();
                    break;
                case F_STATUS:
                    status = cursor.readInt();
                    break;
                case F_PAIRING_REQUEST_ACK: {
                    Cursor ack = cursor.readMessage();
                    kind = Kind.PAIRING_REQUEST_ACK;
                    while (ack.hasMore()) {
                        int f = ack.nextField();
                        if (f == 1) {
                            serverName = ack.readString();
                        } else {
                            ack.skip();
                        }
                    }
                    break;
                }
                case F_OPTIONS:
                    kind = Kind.OPTIONS;
                    cursor.skip();
                    break;
                case F_CONFIGURATION_ACK:
                    kind = Kind.CONFIGURATION_ACK;
                    cursor.skip();
                    break;
                case F_SECRET_ACK: {
                    Cursor ack = cursor.readMessage();
                    kind = Kind.SECRET_ACK;
                    while (ack.hasMore()) {
                        int f = ack.nextField();
                        if (f == 1) {
                            secretAck = ack.readBytes();
                        } else {
                            ack.skip();
                        }
                    }
                    break;
                }
                default:
                    cursor.skip();
                    break;
            }
        }
        return new Parsed(version, status, kind, serverName, secretAck);
    }

    /** Reason text for a non-OK pairing status. */
    public static String statusText(int status) {
        switch (status) {
            case STATUS_ERROR: return "the TV reported a pairing error";
            case STATUS_BAD_CONFIGURATION: return "the TV rejected the pairing configuration";
            case STATUS_BAD_SECRET: return "the TV rejected the pairing code";
            default: return "unexpected pairing status " + status;
        }
    }

    static byte[] concat(byte[] a, byte[] b) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(a);
            out.write(b);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }
}
