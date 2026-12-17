package com.sherook.tvremote;

import com.sherook.tvremote.proto.Cursor;
import com.sherook.tvremote.proto.KeyCodes;
import com.sherook.tvremote.proto.PairingMessages;
import com.sherook.tvremote.proto.Proto;
import com.sherook.tvremote.proto.RemoteMessages;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class MessagesTest {
    @Test
    public void keyInjectMatchesTheWireFormat() throws Exception {
        byte[] message = RemoteMessages.key(KeyCodes.DPAD_UP);
        byte[] expected = {
                0x52, 0x04,             // field 10, length 4
                0x08, 0x13,             // key_code = 19 (DPAD_UP)
                0x10, 0x03              // direction = 3 (SHORT)
        };
        assertEquals(TestData.hex(expected), TestData.hex(message));
    }

    @Test
    public void longPressUsesStartAndEndDirections() throws Exception {
        byte[] start = RemoteMessages.key(KeyCodes.VOLUME_UP, KeyCodes.DIRECTION_START_LONG);
        assertEquals("520408181001", TestData.hex(start));
        byte[] end = RemoteMessages.key(KeyCodes.VOLUME_UP, KeyCodes.DIRECTION_END_LONG);
        assertEquals("520408181002", TestData.hex(end));
    }

    @Test
    public void parsesTvConfigureWithDeviceInfo() throws Exception {
        byte[] deviceInfo = Proto.build(out -> {
            Proto.writeString(out, 1, "B7K");
            Proto.writeString(out, 2, "TCL");
            Proto.writeString(out, 6, "7.0.1");
        });
        byte[] configure = Proto.build(out -> {
            Proto.writeInt(out, 1, RemoteMessages.FEATURE_PING | RemoteMessages.FEATURE_KEY);
            Proto.writeMessage(out, 2, deviceInfo);
        });
        byte[] frame = Proto.build(out -> Proto.writeMessage(out, RemoteMessages.F_CONFIGURE, configure));
        RemoteMessages.Parsed parsed = RemoteMessages.parse(frame);
        assertEquals(RemoteMessages.F_CONFIGURE, parsed.field);
        assertEquals(RemoteMessages.FEATURE_PING | RemoteMessages.FEATURE_KEY, parsed.supportedFeatures);
        assertEquals("TCL", parsed.vendor);
        assertEquals("B7K", parsed.model);
        assertEquals("7.0.1", parsed.swVersion);
    }

    @Test
    public void parsesStartPingAndVolume() throws Exception {
        byte[] start = Proto.build(out -> Proto.writeMessage(out, RemoteMessages.F_START,
                Proto.build(inner -> Proto.writeBool(inner, 1, true))));
        assertTrue(RemoteMessages.parse(start).started);

        byte[] ping = Proto.build(out -> Proto.writeMessage(out, RemoteMessages.F_PING_REQUEST,
                Proto.build(inner -> {
                    Proto.writeInt(inner, 1, 77);
                    Proto.writeInt(inner, 2, 1);
                })));
        RemoteMessages.Parsed pingParsed = RemoteMessages.parse(ping);
        assertEquals(RemoteMessages.F_PING_REQUEST, pingParsed.field);
        assertEquals(77, pingParsed.pingValue);

        byte[] volume = Proto.build(out -> Proto.writeMessage(out, RemoteMessages.F_SET_VOLUME_LEVEL,
                Proto.build(inner -> {
                    Proto.writeInt(inner, 6, 100);
                    Proto.writeInt(inner, 7, 24);
                    Proto.writeBool(inner, 8, false);
                })));
        RemoteMessages.Parsed volumeParsed = RemoteMessages.parse(volume);
        assertTrue(volumeParsed.hasVolume);
        assertEquals(100, volumeParsed.volumeMax);
        assertEquals(24, volumeParsed.volumeLevel);
        assertFalse(volumeParsed.volumeMuted);
    }

    @Test
    public void pingResponseEchoesTheValue() throws Exception {
        assertEquals("4a020877", TestData.hex(RemoteMessages.pingResponse(0x77)));
    }

    @Test
    public void pairingRequestCarriesServiceAndClientName() throws Exception {
        byte[] message = PairingMessages.pairingRequest("Sherook TV Remote 4F2A");
        Cursor cursor = new Cursor(message);
        assertEquals(PairingMessages.F_PROTOCOL_VERSION, cursor.nextField());
        assertEquals(PairingMessages.PROTOCOL_VERSION, cursor.readInt());
        assertEquals(PairingMessages.F_STATUS, cursor.nextField());
        assertEquals(PairingMessages.STATUS_OK, cursor.readInt());
        assertEquals(PairingMessages.F_PAIRING_REQUEST, cursor.nextField());
        Cursor request = cursor.readMessage();
        assertEquals(1, request.nextField());
        assertEquals("atvremote", request.readString());
        assertEquals(2, request.nextField());
        assertEquals("Sherook TV Remote 4F2A", request.readString());
    }

    @Test
    public void parsesPairingAckAndStatus() throws Exception {
        byte[] ack = Proto.build(out -> {
            Proto.writeInt(out, PairingMessages.F_PROTOCOL_VERSION, PairingMessages.PROTOCOL_VERSION);
            Proto.writeInt(out, PairingMessages.F_STATUS, PairingMessages.STATUS_OK);
            Proto.writeMessage(out, PairingMessages.F_PAIRING_REQUEST_ACK,
                    Proto.build(inner -> Proto.writeString(inner, 1, "Living room TV")));
        });
        PairingMessages.Parsed parsed = PairingMessages.parse(ack);
        assertEquals(PairingMessages.Kind.PAIRING_REQUEST_ACK, parsed.kind);
        assertEquals("Living room TV", parsed.serverName);
        assertTrue(parsed.isOk());

        byte[] bad = Proto.build(out -> {
            Proto.writeInt(out, PairingMessages.F_PROTOCOL_VERSION, PairingMessages.PROTOCOL_VERSION);
            Proto.writeInt(out, PairingMessages.F_STATUS, PairingMessages.STATUS_BAD_SECRET);
        });
        PairingMessages.Parsed rejected = PairingMessages.parse(bad);
        assertFalse(rejected.isOk());
        assertNotNull(PairingMessages.statusText(rejected.status));
    }

    @Test
    public void optionsNegotiateSixHexadecimalSymbols() throws Exception {
        byte[] options = PairingMessages.options();
        Cursor cursor = new Cursor(options);
        cursor.nextField();
        cursor.readInt();
        cursor.nextField();
        cursor.readInt();
        assertEquals(PairingMessages.F_OPTIONS, cursor.nextField());
        Cursor body = cursor.readMessage();
        assertEquals(1, body.nextField());
        Cursor encoding = body.readMessage();
        assertEquals(1, encoding.nextField());
        assertEquals(PairingMessages.ENCODING_HEXADECIMAL, encoding.readInt());
        assertEquals(2, encoding.nextField());
        assertEquals(6, encoding.readInt());
        assertEquals(3, body.nextField());
        assertEquals(PairingMessages.ROLE_INPUT, body.readInt());
    }
}
