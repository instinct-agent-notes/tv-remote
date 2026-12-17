package com.sherook.tvremote;

import com.sherook.tvremote.proto.Cursor;
import com.sherook.tvremote.proto.Proto;
import com.sherook.tvremote.proto.RemoteMessages;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The phone-to-TV text channel: the two messages the phone sends and the show-request the TV sends
 * back. Field numbers are the ones in remotemessage.proto, so a wrong number here means the TV
 * ignores the text without an error.
 */
public class ImeTest {

    /** Decodes the single payload field of a RemoteMessage and returns its body. */
    private static Cursor payload(byte[] message, int expectedField) throws IOException {
        Cursor outer = new Cursor(message);
        assertEquals("payload field", expectedField, outer.nextField());
        Cursor inner = outer.readMessage();
        assertFalse("one payload per message", outer.hasMore());
        return inner;
    }

    @Test
    public void keyInjectAsksTheTvForAKeyboardOnFieldTwenty() throws IOException {
        byte[] message = RemoteMessages.imeKeyInject(7, 2, "hello", 5, 5, "Search");

        Cursor inject = payload(message, RemoteMessages.F_IME_KEY_INJECT);
        assertEquals(20, RemoteMessages.F_IME_KEY_INJECT);

        int appInfoField = inject.nextField();
        assertEquals(1, appInfoField);
        Cursor appInfo = inject.readMessage();
        assertEquals(1, appInfo.nextField());
        assertEquals(7, appInfo.readInt());
        assertEquals(10, appInfo.nextField());
        assertEquals("TV Remote", appInfo.readString());
        assertEquals(12, appInfo.nextField());
        assertEquals(RemoteMessages.CLIENT_PACKAGE, appInfo.readString());
        assertFalse(appInfo.hasMore());

        assertEquals(2, inject.nextField());
        Cursor status = inject.readMessage();
        // The TV's own counters are echoed back: ime_counter, then field_counter, then the text.
        assertEquals(1, status.nextField());
        assertEquals(7, status.readInt());
        assertEquals(2, status.nextField());
        assertEquals(2, status.readInt());
        assertEquals(3, status.nextField());
        assertEquals("hello", status.readString());
        assertEquals(4, status.nextField());
        assertEquals(5, status.readInt());
        assertEquals(5, status.nextField());
        assertEquals(5, status.readInt());
        assertEquals(6, status.nextField());
        assertEquals("Search", status.readString());
        assertFalse(status.hasMore());
        assertFalse(inject.hasMore());
    }

    @Test
    public void aMismatchedCounterIsDroppedAndAMatchedOneGoesThrough() throws Exception {
        // What the TV sends: an edit with its counters, which the app must echo back.
        byte[] fromTv = RemoteMessages.imeBatchEdit(4, 9, "hel", 3, 3);
        RemoteMessages.Parsed parsed = RemoteMessages.parse(fromTv);
        assertEquals(RemoteMessages.F_IME_BATCH_EDIT, parsed.field);
        assertTrue(parsed.hasImeCounters);
        assertEquals(4, parsed.imeCounter);
        assertEquals(9, parsed.imeFieldCounter);

        com.sherook.tvremote.app.ImeState state = new com.sherook.tvremote.app.ImeState();
        assertTrue("the first message adopts the TV's counters", state.accept(4, 9));
        assertFalse("a late, older edit is refused", state.accept(2, 9));

        byte[] inject = RemoteMessages.imeKeyInject(state.nextImeCounter(), state.fieldCounter(),
                "l", 4, 4, "TV Remote");
        RemoteMessages.Parsed sent = RemoteMessages.parse(inject);
        assertEquals(RemoteMessages.F_IME_KEY_INJECT, sent.field);
        assertEquals(5, sent.imeCounter);
        assertEquals(9, sent.imeFieldCounter);
        assertEquals("l", sent.textFieldValue);
    }

    @Test
    public void keyInjectOmitsAnEmptyLabel() throws IOException {
        Cursor inject = payload(RemoteMessages.imeKeyInject(1, "", 0, 0, ""), RemoteMessages.F_IME_KEY_INJECT);
        assertEquals(1, inject.nextField());
        inject.readMessage();
        assertEquals(2, inject.nextField());
        Cursor status = inject.readMessage();
        while (status.hasMore()) {
            int field = status.nextField();
            if (status.wireType() == Proto.WIRE_LENGTH) {
                assertFalse("no label field when the TV sent none", field == 6);
                status.readString();
            } else {
                status.readInt();
            }
        }
    }

    @Test
    public void batchEditCarriesTheWholeFieldOnFieldTwentyOne() throws IOException {
        byte[] message = RemoteMessages.imeBatchEdit(3, 9, "netflix", 7, 7);

        Cursor batch = payload(message, RemoteMessages.F_IME_BATCH_EDIT);
        assertEquals(21, RemoteMessages.F_IME_BATCH_EDIT);
        assertEquals(1, batch.nextField());
        assertEquals(3, batch.readInt());
        assertEquals(2, batch.nextField());
        assertEquals(9, batch.readInt());
        assertEquals(3, batch.nextField());
        Cursor edit = batch.readMessage();
        assertEquals(1, edit.nextField());
        assertEquals(0, edit.readInt());
        assertEquals(2, edit.nextField());
        Cursor status = edit.readMessage();
        assertEquals(1, status.nextField());
        assertEquals(7, status.readInt());
        assertEquals(2, status.nextField());
        assertEquals(7, status.readInt());
        assertEquals(3, status.nextField());
        assertEquals("netflix", status.readString());
        assertFalse(status.hasMore());
        assertFalse(edit.hasMore());
        assertFalse(batch.hasMore());
    }

    @Test
    public void showRequestFromTheTvReportsTheField() throws IOException {
        byte[] status = Proto.build(out -> {
            Proto.writeInt(out, 1, 4);
            Proto.writeString(out, 2, "stranger");
            Proto.writeInt(out, 3, 8);
            Proto.writeInt(out, 4, 8);
            Proto.writeString(out, 6, "Search");
        });
        byte[] show = Proto.build(out -> {
            Proto.writeMessage(out, 1, new byte[] {});
            Proto.writeMessage(out, 2, status);
        });
        byte[] message = Proto.build(out -> Proto.writeMessage(out, 22, show));

        RemoteMessages.Parsed parsed = RemoteMessages.parse(message);
        assertEquals(RemoteMessages.F_IME_SHOW_REQUEST, parsed.field);
        assertTrue(parsed.hasTextField);
        assertEquals(4, parsed.textFieldCounter);
        assertEquals("stranger", parsed.textFieldValue);
        assertEquals("Search", parsed.textFieldLabel);
    }

    /** A show request without a text field means the field went away, not that one is open. */
    @Test
    public void showRequestWithoutFieldCarriesNoValue() throws IOException {
        byte[] show = Proto.build(out -> Proto.writeMessage(out, 1, new byte[] {}));
        RemoteMessages.Parsed parsed = RemoteMessages.parse(
                Proto.build(out -> Proto.writeMessage(out, 22, show)));
        assertTrue(parsed.hasTextField);
        assertEquals(0, parsed.textFieldCounter);
        assertNull(parsed.textFieldValue);
        assertNull(parsed.textFieldLabel);
    }

    /** The client asks for IME only when the TV offered it. */
    @Test
    public void negotiatedFeaturesKeepImeOnlyWhenOffered() {
        int withIme = RemoteMessages.FEATURE_IME | RemoteMessages.FEATURE_KEY;
        assertEquals(RemoteMessages.FEATURE_IME | RemoteMessages.FEATURE_KEY,
                RemoteMessages.negotiated(withIme));
        assertEquals(RemoteMessages.FEATURE_KEY,
                RemoteMessages.negotiated(RemoteMessages.FEATURE_KEY));
    }
}
