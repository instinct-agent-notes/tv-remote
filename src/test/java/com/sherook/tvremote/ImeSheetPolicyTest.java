package com.sherook.tvremote;

import com.sherook.tvremote.app.ImeSheetPolicy;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** When the typing sheet may open by itself, and when it must stay shut. */
public class ImeSheetPolicyTest {

    @Test
    public void aFocusedFieldOpensTheSheetOnce() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        assertTrue("the first announcement opens it", policy.shouldOpen("Search", true));
        assertFalse("a repeat of the same field does not open it again",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void nothingOpensWhileTheAppIsNotInFront() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        assertFalse("a background app must not pop a dialog",
                policy.shouldOpen("Search", false));
        assertTrue("once it is in front, the field still opens it",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void aClosedSheetStaysClosedForThatField() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        assertFalse("closing it must not be undone by the next announcement",
                policy.shouldOpen("Search", true));
        assertFalse(policy.shouldOpen("Search", true));
    }

    @Test
    public void aDifferentFieldMayOpenItAgain() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        assertTrue("a different field is a different question", policy.shouldOpen("Email", true));
    }

    @Test
    public void aNewFieldAfterTheOldOneClosedMayOpenItAgain() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        assertTrue(policy.shouldOpen("Search", true));
        policy.onSheetClosed("Search");
        policy.onFieldClosed();
        assertTrue("the same app opening its field again is a new field",
                policy.shouldOpen("Search", true));
    }

    @Test
    public void anUnknownFieldKeyNeverOpensIt() {
        ImeSheetPolicy policy = new ImeSheetPolicy();
        assertFalse(policy.shouldOpen(null, true));
    }
}
