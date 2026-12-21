package com.sherook.tvremote;

import com.sherook.tvremote.app.ImeSheetPolicy;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** When the typing sheet may open by itself, and when it must stay shut. */
public class ImeSheetPolicyTest {

    /** A policy that has seen the session snapshot and then a key press: he is driving. */
    private static ImeSheetPolicy afterSnapshotAndKey() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        policy.onSessionReady();
        assertFalse("the snapshot never opens the sheet",
                policy.shouldOpen("The TV's text field", true));
        policy.onUserKey();
        return policy;
    }

    @Test
    public void theFirstFieldOfASessionIsOnlyASnapshot() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        policy.onSessionReady();
        assertFalse("coming up on a TV that already has a field must not open anything",
                policy.shouldOpen("Search", true));
        assertFalse("nor before he presses anything",
                policy.shouldOpen("Email", true));
        policy.onUserKey();
        assertTrue("after a key press the TV asking for text opens it",
                policy.shouldOpenForShowRequest("Email", true));
    }

    @Test
    public void aShowRequestAfterAKeyPressOpensTheSheet() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertTrue("the TV asking to show a text field is the request",
                policy.shouldOpenForShowRequest("The TV's text field", true));
        assertFalse("and not twice for the same field",
                policy.shouldOpenForShowRequest("The TV's text field", true));
    }

    @Test
    public void aShowRequestBeforeAnyKeyPressDoesNotOpen() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        policy.onSessionReady();
        assertFalse("a show request that comes with the snapshot is the set describing itself",
                policy.shouldOpenForShowRequest("Search", true));
    }

    @Test
    public void aShowRequestOpensEvenForTheFieldAlreadyKnown() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertFalse("the same field name is not a change on its own",
                policy.shouldOpen("The TV's text field", true));
        assertTrue("but the TV asking for text is",
                policy.shouldOpenForShowRequest("The TV's text field", true));
    }

    @Test
    public void resumingTheAppNeverOpensTheSheet() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        policy.onSessionReady();
        assertFalse("coming back to the app is not a request for text",
                policy.shouldOpen("Search", true));
        assertFalse("and neither is the second announcement of the same field",
                policy.shouldOpen("Search", true));
        policy.onUserKey();
        assertFalse("even after a key press the same field stays closed to him",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void aChangedFieldOpensItOnce() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertTrue("a field that is not the known one opens it", policy.shouldOpen("Search", true));
        assertFalse("a repeat of the same field does not open it again",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void nothingOpensWhileTheAppIsNotInFront() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertFalse("a background app must not pop a dialog", policy.shouldOpen("Search", false));
        assertFalse("and that announcement was not a request either",
                policy.shouldOpen("Search", true));
        assertFalse("nor a show request from the background",
                policy.shouldOpenForShowRequest("Email", false));
    }

    @Test
    public void aClosedSheetStaysClosedForThatField() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        assertFalse("closing it must not be undone by the next announcement",
                policy.shouldOpen("Search", true));
        assertFalse(policy.shouldOpen("Search", true));
        assertFalse("nor by a show request for the same field",
                policy.shouldOpenForShowRequest("Search", true));
    }

    @Test
    public void aDifferentFieldMayOpenItAgain() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        assertTrue("a different field is a different question", policy.shouldOpen("Email", true));
    }

    @Test
    public void aNewFieldAfterTheOldOneClosedMayOpenItAgain() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        policy.onFieldClosed();
        assertTrue("the same app opening its field again is a new field",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void anUnknownFieldKeyNeverOpensIt() {
        ImeSheetPolicy policy = afterSnapshotAndKey();
        assertFalse(policy.shouldOpen(null, true));
        assertFalse(policy.shouldOpenForShowRequest(null, true));
    }
}
