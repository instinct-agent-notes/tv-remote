package com.sherook.tvremote;

import com.sherook.tvremote.app.WakeRetry;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * The wake sequence stops the moment the TV is READY.
 *
 * <p>1.2.8 kept asking for a connection on a set cadence and closed the session that had just come
 * up, then sent the whole packet set again. These are the four cases that decide it.
 */
public class WakeRetryTest {
    @Test
    public void readyStopsTheSequenceImmediately() {
        assertEquals(WakeRetry.Step.STOP, WakeRetry.step(true, false, 0, 18000));
        assertEquals(WakeRetry.Step.STOP, WakeRetry.step(true, true, 500, 18000));
        assertEquals(WakeRetry.Step.STOP, WakeRetry.step(true, false, 17000, 18000));
    }

    @Test
    public void anAttemptInFlightIsWaitedOnNotDuplicated() {
        assertEquals(WakeRetry.Step.WAIT, WakeRetry.step(false, true, 250, 18000));
    }

    @Test
    public void withoutAnAttemptTheSequenceAsksForOne() {
        assertEquals(WakeRetry.Step.CONNECT, WakeRetry.step(false, false, 250, 18000));
    }

    @Test
    public void theWindowEndsTheSequence() {
        assertEquals(WakeRetry.Step.STOP, WakeRetry.step(false, false, 18000, 18000));
        assertEquals(WakeRetry.Step.STOP, WakeRetry.step(false, true, 20000, 18000));
    }
}
