package com.sherook.tvremote;

import com.sherook.tvremote.app.WakeGuard;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * One wake attempt at a time.
 *
 * <p>A second press while a wake is running must send nothing at all, and the button must work again
 * once the attempt is over, whether the TV came up or the attempt ended with its sentence.
 */
public class WakeGuardTest {
    @Test
    public void aSecondPressDuringAnAttemptIsRefused() {
        WakeGuard guard = new WakeGuard();
        assertTrue("the first press takes the attempt", guard.begin());
        assertFalse("a second press must send nothing", guard.begin());
        assertTrue(guard.isActive());
    }

    @Test
    public void theButtonWorksAgainAfterTheTvCameUp() {
        WakeGuard guard = new WakeGuard();
        assertTrue(guard.begin());
        guard.end();
        assertFalse(guard.isActive());
        assertTrue("after READY a new attempt is allowed", guard.begin());
    }

    @Test
    public void theButtonWorksAgainAfterAFailedAttempt() {
        WakeGuard guard = new WakeGuard();
        assertTrue(guard.begin());
        guard.end();
        assertTrue("after the plain sentence a new attempt is allowed", guard.begin());
    }
}
