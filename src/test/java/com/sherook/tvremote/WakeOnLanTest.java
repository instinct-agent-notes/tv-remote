package com.sherook.tvremote;

import com.sherook.tvremote.app.WakeOnLan;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Wake on LAN: the packet layout, the MAC formats people actually type, and the two checks that
 * decide whether a broadcast could reach the TV at all.
 */
public class WakeOnLanTest {

    private static final byte[] MAC = {(byte) 0xA4, 0x2B, (byte) 0x8C, 0x1D, (byte) 0x9F, 0x03};

    @Test
    public void packetIsSixBroadcastBytesThenTheMacSixteenTimes() {
        byte[] packet = WakeOnLan.packet(MAC);
        assertEquals(6 + 6 * 16, packet.length);
        for (int i = 0; i < 6; i++) {
            assertEquals("sync byte " + i, 0xFF, packet[i] & 0xFF);
        }
        for (int copy = 0; copy < 16; copy++) {
            for (int i = 0; i < 6; i++) {
                assertEquals("copy " + copy + " byte " + i, MAC[i], packet[6 + copy * 6 + i]);
            }
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void packetRejectsAShortMac() {
        WakeOnLan.packet(new byte[] {1, 2, 3});
    }

    @Test
    public void parseMacTakesTheThreeUsualForms() {
        assertArrayEquals(MAC, WakeOnLan.parseMac("A4:2B:8C:1D:9F:03"));
        assertArrayEquals(MAC, WakeOnLan.parseMac("a4-2b-8c-1d-9f-03"));
        assertArrayEquals(MAC, WakeOnLan.parseMac("a42b8c1d9f03"));
        assertArrayEquals(MAC, WakeOnLan.parseMac("  A4:2B:8C:1D:9F:03  "));
    }

    @Test
    public void parseMacRejectsWhatIsNotAMac() {
        assertNull(WakeOnLan.parseMac(null));
        assertNull(WakeOnLan.parseMac(""));
        assertNull(WakeOnLan.parseMac("A4:2B:8C:1D:9F"));
        assertNull(WakeOnLan.parseMac("A4:2B:8C:1D:9F:03:11"));
        assertNull(WakeOnLan.parseMac("ZZ:2B:8C:1D:9F:03"));
    }

    @Test
    public void formatMacRoundTripsAndUppercases() {
        assertEquals("A4:2B:8C:1D:9F:03", WakeOnLan.formatMac(MAC));
        assertArrayEquals(MAC, WakeOnLan.parseMac(WakeOnLan.formatMac(MAC)));
        assertEquals("", WakeOnLan.formatMac(null));
        assertEquals("", WakeOnLan.formatMac(new byte[3]));
    }

    @Test
    public void broadcastAddressFollowsThePrefixLength() {
        assertEquals("192.168.1.255", WakeOnLan.broadcastFor("192.168.1.24", 24));
        assertEquals("192.168.255.255", WakeOnLan.broadcastFor("192.168.1.24", 16));
        assertEquals("10.255.255.255", WakeOnLan.broadcastFor("10.4.9.7", 8));
        assertEquals("192.168.1.24", WakeOnLan.broadcastFor("192.168.1.24", 32));
        assertNull(WakeOnLan.broadcastFor("192.168.1.24", 0));
        assertNull(WakeOnLan.broadcastFor("not an address", 24));
    }

    @Test
    public void sameSubnetComparesOnlyTheNetworkBits() {
        assertTrue(WakeOnLan.sameSubnet("192.168.1.24", "192.168.1.77", 24));
        assertFalse(WakeOnLan.sameSubnet("192.168.1.24", "192.168.2.77", 24));
        assertTrue(WakeOnLan.sameSubnet("192.168.1.24", "192.168.2.77", 16));
        assertFalse(WakeOnLan.sameSubnet("192.168.1.24", "10.0.0.5", 8));
        assertFalse(WakeOnLan.sameSubnet("192.168.1.24", null, 24));
        assertFalse(WakeOnLan.sameSubnet("192.168.1.24", "192.168.1.5", 40));
    }

    /** The TV's own address is added, not substituted for the two broadcasts. */
    @Test
    public void theTvAddressIsAThirdTargetNotAReplacement() {
        assertArrayEquals(new String[] {"255.255.255.255", "192.168.1.255", "192.168.1.77"},
                WakeOnLan.targets("192.168.1.255", "192.168.1.77"));
        // Without a known host the two broadcasts are exactly what 1.2.6 sent.
        assertArrayEquals(new String[] {"255.255.255.255", "192.168.1.255"},
                WakeOnLan.targets("192.168.1.255", null));
        assertArrayEquals(new String[] {"255.255.255.255"},
                WakeOnLan.targets(null, null));
        // A host that is already one of the broadcasts is not sent twice.
        assertArrayEquals(new String[] {"255.255.255.255", "192.168.1.255"},
                WakeOnLan.targets("192.168.1.255", "192.168.1.255"));
        assertArrayEquals(new String[] {"255.255.255.255", "192.168.1.77"},
                WakeOnLan.targets("", "192.168.1.77"));
    }

    /** A MAC that is not six bytes sends nothing rather than a malformed packet. */
    @Test
    public void sendRefusesANullMac() {
        assertFalse(WakeOnLan.send(null, "192.168.1.255"));
    }
}
