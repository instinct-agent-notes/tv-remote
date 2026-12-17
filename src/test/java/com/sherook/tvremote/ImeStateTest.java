package com.sherook.tvremote;

import com.sherook.tvremote.app.ImeState;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The counters the TV uses to decide whether an injection belongs to its field. */
public class ImeStateTest {
    @Test
    public void theFirstMessageAdoptsTheTvsCounters() {
        ImeState state = new ImeState();
        assertTrue(state.accept(7, 3));
        assertEquals(3, state.fieldCounter());
        assertEquals("the next injection continues after the TV's counter", 8,
                state.nextImeCounter());
    }

    @Test
    public void anOlderEditIsRejected() {
        ImeState state = new ImeState();
        state.accept(7, 3);
        assertFalse("a late, older edit must not move the counters back", state.accept(5, 3));
        assertEquals(7, state.imeCounter());
    }

    @Test
    public void aNewFieldIsFollowed() {
        ImeState state = new ImeState();
        state.accept(7, 3);
        assertTrue("a different field counter means the TV moved to a new field", state.accept(9, 4));
        assertEquals(4, state.fieldCounter());
        assertEquals(9, state.imeCounter());
    }

    @Test
    public void theSameCountersAreAccepted() {
        ImeState state = new ImeState();
        state.accept(7, 3);
        assertTrue(state.accept(7, 3));
    }
}
