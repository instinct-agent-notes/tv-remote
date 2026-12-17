package com.sherook.tvremote;

import com.sherook.tvremote.app.WakePolicy;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** A cold start with a stored MAC must wake the TV, not send a key nobody can deliver. */
public class WakePolicyTest {
    @Test
    public void aLiveSessionSendsTheKey() {
        assertEquals(WakePolicy.Action.SEND_KEY, WakePolicy.decide(true, true, true));
        assertEquals(WakePolicy.Action.SEND_KEY, WakePolicy.decide(true, false, true));
    }

    @Test
    public void noSessionWithAMacWakesTheTv() {
        // Cold start: not connected, TV in standby, MAC stored from an earlier session.
        assertEquals(WakePolicy.Action.WAKE, WakePolicy.decide(false, true, true));
    }

    @Test
    public void withoutAMacTheAppExplainsInstead() {
        assertEquals(WakePolicy.Action.EXPLAIN, WakePolicy.decide(false, false, true));
    }

    @Test
    public void withWakeSwitchedOffNothingIsSent() {
        assertEquals(WakePolicy.Action.EXPLAIN, WakePolicy.decide(false, true, false));
    }
}
