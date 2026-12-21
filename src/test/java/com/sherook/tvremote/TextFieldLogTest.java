package com.sherook.tvremote;

import com.sherook.tvremote.net.RemoteClient;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The diagnostics log must never carry what was typed.
 *
 * <p>The TV's text field message carries the field's label and its current value. Both were logged
 * verbatim, and the diagnostics screen can share that log, so a password typed on the TV could leave
 * the phone in a support paste.
 */
public class TextFieldLogTest {
    @Test
    public void theFieldContentIsNotInTheLogLine() {
        String line = RemoteClient.textFieldLogLine(true, "Search", "my-password-123", 7);
        assertFalse("the value must not appear: " + line, line.contains("my-password-123"));
        assertFalse("the label must not appear: " + line, line.contains("Search"));
    }

    @Test
    public void theShapeOfTheEventIsStillUseful() {
        String line = RemoteClient.textFieldLogLine(true, "Search", "my-password-123", 7);
        assertTrue(line.contains("focused=true"));
        assertTrue(line.contains("valueChars=15"));
        assertTrue(line.contains("labelChars=6"));
        assertTrue(line.contains("counter=7"));
    }

    @Test
    public void missingFieldsAreCountedAsZeroNotPrinted() {
        String line = RemoteClient.textFieldLogLine(false, null, null, 0);
        assertEquals("TV text field: focused=false labelChars=0 valueChars=0 counter=0", line);
    }
}
