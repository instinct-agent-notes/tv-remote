package com.sherook.tvremote;

import com.sherook.tvremote.net.ArpTable;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** The TV's MAC comes from the phone's neighbour table, and only when it is really a MAC. */
public class ArpTableTest {
    private static final String TABLE =
            "IP address       HW type     Flags       HW address            Mask     Device\n"
            + "192.168.1.6      0x1         0x2         A4:2B:8C:1D:9F:03     *        wlan0\n"
            + "192.168.1.9      0x1         0x0         00:00:00:00:00:00     *        wlan0\n";

    @Test
    public void findsTheResolvedMacForTheHost() {
        assertEquals("A4:2B:8C:1D:9F:03", ArpTable.parse(TABLE, "192.168.1.6"));
    }

    @Test
    public void anUnresolvedEntryIsNotAMac() {
        assertNull(ArpTable.parse(TABLE, "192.168.1.9"));
    }

    @Test
    public void anAbsentHostIsNull() {
        assertNull(ArpTable.parse(TABLE, "192.168.1.4"));
        assertNull(ArpTable.parse(TABLE, null));
        assertNull(ArpTable.parse(null, "192.168.1.6"));
    }
}
