package com.sherook.tvremote;

import com.sherook.tvremote.app.ImeSheetPolicy;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** When the typing sheet may open by itself, and when it must stay shut. */
public class ImeSheetPolicyTest {

    /** A policy that has already seen the snapshot a session starts with. */
    private static ImeSheetPolicy afterSnapshot() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        policy.onSessionReady();
        assertFalse("the snapshot never opens the sheet",
                policy.shouldOpen("The TV's text field", true));
        return policy;
    }

    @Test
    public void theFirstFieldOfASessionIsOnlyASnapshot() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        policy.onSessionReady();
        assertFalse("coming up on a TV that already has a field must not open anything",
                policy.shouldOpen("Search", true));
        assertTrue("a different field afterwards is a real change",
                policy.shouldOpen("Email", true));
    }

    @Test
    public void resumingTheAppNeverOpensTheSheet() {
        ImeSheetPolicy policy = afterSnapshot();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        policy.onSessionReady();
        assertFalse("coming back to the app is not a request for text",
                policy.shouldOpen("Search", true));
        assertFalse("and neither is the second announcement of the same field",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void aChangedFieldOpensItOnce() {
        ImeSheetPolicy policy = afterSnapshot();
        assertTrue("a field that is not the known one opens it", policy.shouldOpen("Search", true));
        assertFalse("a repeat of the same field does not open it again",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void nothingOpensWhileTheAppIsNotInFront() {
        ImeSheetPolicy policy = afterSnapshot();
        assertFalse("a background app must not pop a dialog", policy.shouldOpen("Search", false));
        assertFalse("and that announcement was not a request either",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void aClosedSheetStaysClosedForThatField() {
        ImeSheetPolicy policy = afterSnapshot();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        assertFalse("closing it must not be undone by the next announcement",
                policy.shouldOpen("Search", true));
        assertFalse(policy.shouldOpen("Search", true));
    }

    @Test
    public void aDifferentFieldMayOpenItAgain() {
        ImeSheetPolicy policy = afterSnapshot();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        assertTrue("a different field is a different question", policy.shouldOpen("Email", true));
    }

    @Test
    public void aNewFieldAfterTheOldOneClosedMayOpenItAgain() {
        ImeSheetPolicy policy = afterSnapshot();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        policy.onFieldClosed();
        assertTrue("the same app opening its field again is a new field",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void anUnknownFieldKeyNeverOpensIt() {
        ImeSheetPolicy policy = afterSnapshot();
        assertFalse(policy.shouldOpen(null, true));
    }
}
