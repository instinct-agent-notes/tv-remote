package com.sherook.tvremote.app;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

/**
 * Wake on LAN: the magic packet and the two checks that decide whether sending it is worth it.
 *
 * <p>The packet is six 0xFF bytes followed by the MAC sixteen times, sent to the broadcast address on
 * UDP port 9. Nothing here can wake a TV that is not listening: the TV's own wake setting, the
 * network passing broadcasts, and the phone being on the same subnet all have to hold.
 */
public final class WakeOnLan {
    public static final int PORT = 9;
    /** The second port a magic packet is conventionally sent to. */
    public static final int PORT_ALT = 7;
    private static final int REPEATS = 16;

    private WakeOnLan() {
    }

    /** "A4:2B:8C:1D:9F:03", "a4-2b-8c-1d-9f-03" or "a42b8c1d9f03" to six bytes, or null. */
    public static byte[] parseMac(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = text.replace(":", "").replace("-", "").replace(".", "").trim();
        if (cleaned.length() != 12) {
            return null;
        }
        byte[] mac = new byte[6];
        for (int i = 0; i < 6; i++) {
            try {
                mac[i] = (byte) Integer.parseInt(cleaned.substring(i * 2, i * 2 + 2), 16);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return mac;
    }

    /** "A4:2B:8C:1D:9F:03", or "" when the bytes make no sense. */
    public static String formatMac(byte[] mac) {
        if (mac == null || mac.length != 6) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < mac.length; i++) {
            if (i > 0) {
                out.append(':');
            }
            out.append(String.format("%02X", mac[i] & 0xFF));
        }
        return out.toString();
    }

    /** Six 0xFF bytes then the MAC sixteen times. */
    public static byte[] packet(byte[] mac) {
        if (mac == null || mac.length != 6) {
            throw new IllegalArgumentException("a MAC address is six bytes");
        }
        byte[] packet = new byte[6 + 6 * REPEATS];
        for (int i = 0; i < 6; i++) {
            packet[i] = (byte) 0xFF;
        }
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            System.arraycopy(mac, 0, packet, 6 + repeat * 6, 6);
        }
        return packet;
    }

    /**
     * The broadcast address for a phone address and prefix length, e.g. 192.168.1.24/24 gives
     * 192.168.1.255. Returns null when the inputs make no sense.
     */
    public static String broadcastFor(String address, int prefixLength) {
        byte[] ip = parseIpv4(address);
        if (ip == null || prefixLength < 1 || prefixLength > 32) {
            return null;
        }
        int mask = prefixLength == 32 ? -1 : ~((1 << (32 - prefixLength)) - 1);
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            out[i] = (byte) ((ip[i] & 0xFF) | ~(mask >> (24 - i * 8)) & 0xFF);
        }
        return (out[0] & 0xFF) + "." + (out[1] & 0xFF) + "." + (out[2] & 0xFF) + "."
                + (out[3] & 0xFF);
    }

    /** True when both addresses sit on the same subnet, so a broadcast can reach the TV. */
    public static boolean sameSubnet(String phoneAddress, String tvAddress, int prefixLength) {
        byte[] a = parseIpv4(phoneAddress);
        byte[] b = parseIpv4(tvAddress);
        if (a == null || b == null || prefixLength < 1 || prefixLength > 32) {
            return false;
        }
        int bits = prefixLength;
        for (int i = 0; i < 4 && bits > 0; i++) {
            int take = Math.min(8, bits);
            int mask = 0xFF << (8 - take) & 0xFF;
            if ((a[i] & mask) != (b[i] & mask)) {
                return false;
            }
            bits -= take;
        }
        return true;
    }

    private static byte[] parseIpv4(String address) {
        if (address == null) {
            return null;
        }
        String[] parts = address.trim().split("\\.");
        if (parts.length != 4) {
            return null;
        }
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            try {
                int value = Integer.parseInt(parts[i]);
                if (value < 0 || value > 255) {
                    return null;
                }
                out[i] = (byte) value;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return out;
    }

    /** Sends the packet to the limited and the subnet broadcast addresses, twice. */
    public static boolean send(byte[] mac, String subnetBroadcast) {
        return send(mac, subnetBroadcast, null);
    }

    /**
     * Sends the packet to the limited broadcast, the subnet broadcast and the TV's own address.
     *
     * <p>Some sets ignore a broadcast and only wake from a datagram addressed to them, so the TV's
     * own address is a third target rather than a replacement for the two that were already sent.
     */
    public static boolean send(byte[] mac, String subnetBroadcast, String unicast) {
        if (mac == null) {
            return false;
        }
        byte[] packet = packet(mac);
        boolean sentAny = false;
        String[] targets = targets(subnetBroadcast, unicast);
        for (int round = 0; round < 2; round++) {
            for (String target : targets) {
                DatagramSocket socket = null;
                try {
                    socket = new DatagramSocket();
                    socket.setBroadcast(true);
                    for (int port : new int[] {PORT, PORT_ALT}) {
                        try {
                            socket.send(new DatagramPacket(packet, packet.length,
                                    InetAddress.getByName(target), port));
                            // One line per send: the diagnostics show which target went out and
                            // which one the set answered, since only the TV knows the difference.
                            ProtocolLog.add("wake packet -> " + target + ":" + port);
                            sentAny = true;
                        } catch (IOException e) {
                            ProtocolLog.add("wake packet -> " + target + ":" + port + " failed: "
                                    + e.getClass().getSimpleName());
                        }
                    }
                } catch (IOException e) {
                    // A blocked broadcast is the normal failure here; try the next target.
                    ProtocolLog.add("wake packet -> " + target + " failed: "
                            + e.getClass().getSimpleName());
                } finally {
                    if (socket != null) {
                        socket.close();
                    }
                }
            }
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return sentAny;
    }

    /**
     * The addresses a wake packet goes to: the limited broadcast, the subnet broadcast, and the TV's
     * own address when it is known and not already covered.
     */
    public static String[] targets(String subnetBroadcast, String unicast) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        out.add("255.255.255.255");
        if (subnetBroadcast != null && subnetBroadcast.length() > 0
                && !out.contains(subnetBroadcast)) {
            out.add(subnetBroadcast);
        }
        if (unicast != null && unicast.length() > 0 && !out.contains(unicast)) {
            out.add(unicast);
        }
        return out.toArray(new String[0]);
    }
}
