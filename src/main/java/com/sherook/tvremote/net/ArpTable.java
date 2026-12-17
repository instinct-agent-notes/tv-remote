package com.sherook.tvremote.net;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * The TV's hardware address, read from the phone's own neighbour table.
 *
 * <p>Wake on LAN needs the real MAC. The TV's certificate does not always carry one (a TCL set puts
 * a description in its dnQualifier), so after a successful probe the address is looked up here: the
 * phone has just talked to the set, so the kernel knows its MAC.
 */
public final class ArpTable {
    private static final String ARP_FILE = "/proc/net/arp";

    private ArpTable() {
    }

    /** The whole neighbour table, or "" when it cannot be read. */
    public static String read() {
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader(ARP_FILE));
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line).append('\n');
            }
            return text.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Throwable ignored) {
                    // done with it
                }
            }
        }
    }

    /** The MAC for this address from the kernel's table, or null when it is not there. */
    public static String lookup(String host) {
        if (host == null || host.length() == 0) {
            return null;
        }
        BufferedReader reader = null;
        try {
            return parse(read(), host);
        } catch (Throwable t) {
            return null;
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Throwable ignored) {
                    // done with it
                }
            }
        }
    }

    /**
     * The MAC for {@code host} in an /proc/net/arp dump, or null.
     *
     * <p>The table is: IP address, HW type, Flags, HW address, Mask, Device. A zero flag or an
     * all-zero address means the entry is not resolved yet, which is not a MAC.
     */
    public static String parse(String table, String host) {
        if (table == null || host == null) {
            return null;
        }
        for (String line : table.split("\n")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 4 || "IP".equals(parts[0])) {
                continue;
            }
            if (!parts[0].equals(host.trim())) {
                continue;
            }
            String flags = parts[2];
            String mac = parts[3];
            if ("0x0".equals(flags)) {
                return null;
            }
            if (!ServerCertInfo.looksLikeMac(mac)) {
                return null;
            }
            if (ServerCertInfo.normalizeMac(mac).equals("000000000000")) {
                return null;
            }
            return mac;
        }
        return null;
    }
}
