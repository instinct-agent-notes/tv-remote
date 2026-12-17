package com.sherook.tvremote;

import com.sherook.tvremote.net.Reachability;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * "The TV is on the network but its service is asleep" and "the TV has dropped off Wi-Fi" are
 * different answers, and only one of them is the app's to fix.
 */
public class ReachabilityTest {
    private static final String TABLE =
            "IP address       HW type     Flags       HW address            Mask     Device\n"
            + "192.168.1.6      0x1         0x2         A4:2B:8C:1D:9F:03     *        wlan0\n"
            + "192.168.1.9      0x1         0x0         00:00:00:00:00:00     *        wlan0\n";

    @Test
    public void aResolvedNeighbourMeansTheTvIsOnTheNetwork() {
        assertEquals(Reachability.Status.ON_NETWORK, Reachability.parse(TABLE, "192.168.1.6"));
    }

    @Test
    public void anUnresolvedEntryIsNotProofOfAnything() {
        assertEquals(Reachability.Status.NOT_RESOLVED, Reachability.parse(TABLE, "192.168.1.9"));
    }

    @Test
    public void anAbsentAddressMeansTheTvIsGone() {
        assertEquals(Reachability.Status.ABSENT, Reachability.parse(TABLE, "192.168.1.4"));
        assertEquals(Reachability.Status.ABSENT, Reachability.parse("", "192.168.1.4"));
    }

    @Test
    public void theTwoCasesReadDifferentlyOnScreen() {
        String onNetwork = Reachability.describe(Reachability.Status.ON_NETWORK);
        String gone = Reachability.describe(Reachability.Status.ABSENT);
        assertTrue(onNetwork.contains("remote service"));
        assertTrue(gone.contains("not on the network"));
        assertTrue("the gone case must say the app cannot fix it", gone.contains("no app"));
    }
}
