package com.sherook.tvremote.net;

/**
 * Is the TV on the network at all?
 *
 * <p>This is the difference between "the set is up but its remote service is asleep" and "the set has
 * dropped off Wi-Fi in standby, so nothing on the phone can wake it". Without it the app gets blamed
 * for the TV's own power behaviour.
 *
 * <p>Cheap by design: the phone's neighbour table first, one short TCP attempt to the remote port
 * only when the table has nothing useful, and no polling.
 */
public final class Reachability {
    public enum Status {
        /** The phone has a resolved neighbour entry: the set is on this network. */
        ON_NETWORK,
        /** An entry exists but the address never resolved. */
        NOT_RESOLVED,
        /** Nothing in the table for this address. */
        ABSENT
    }

    private Reachability() {
    }

    /** Reads the neighbour table. */
    public static Status fromArpTable(String host) {
        String table = ArpTable.read();
        return parse(table, host);
    }

    /** The same decision from a table dump, so it can be tested. */
    public static Status parse(String table, String host) {
        if (table == null || host == null) {
            return Status.ABSENT;
        }
        for (String line : table.split("\n")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 4 || "IP".equals(parts[0]) || !parts[0].equals(host.trim())) {
                continue;
            }
            String flags = parts[2];
            String mac = parts[3];
            if ("0x0".equals(flags) || "00:00:00:00:00:00".equals(mac)
                    || !ServerCertInfo.looksLikeMac(mac)) {
                return Status.NOT_RESOLVED;
            }
            return Status.ON_NETWORK;
        }
        return Status.ABSENT;
    }

    /**
     * The full check: the table first, then one short TCP attempt.
     *
     * <p>One attempt, short timeout, nothing in the background.
     */
    public static Status check(String host, int timeoutMillis) {
        Status status = fromArpTable(host);
        if (status == Status.ON_NETWORK) {
            return status;
        }
        if (tcpReachable(host, timeoutMillis)) {
            return Status.ON_NETWORK;
        }
        return status;
    }

    private static boolean tcpReachable(String host, int timeoutMillis) {
        java.net.Socket socket = null;
        try {
            socket = new java.net.Socket();
            socket.connect(new java.net.InetSocketAddress(host, 6466), Math.max(100, timeoutMillis));
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            SocketCloser.closeQuietly(socket);
        }
    }

    /** What the screen says about it. */
    public static String describe(Status status) {
        switch (status) {
            case ON_NETWORK:
                return "The TV is on the network but its remote service is not answering";
            case NOT_RESOLVED:
                return "The TV's address is known but it has not answered the network";
            default:
                return "The TV is not on the network at all - it has dropped off Wi-Fi in standby, "
                        + "so no app on this phone can wake it";
        }
    }
}
