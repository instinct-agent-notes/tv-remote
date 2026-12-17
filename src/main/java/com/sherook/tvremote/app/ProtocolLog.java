package com.sherook.tvremote.app;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.Locale;

/**
 * The last 200 protocol events, with timestamps.
 *
 * <p>When a TV accepts pairing but refuses commands, the only way to see why without a cable is to
 * record every message in and out and hand the log back. Entries are short and bounded so this can
 * run on every session.
 */
public final class ProtocolLog {
    private static final int CAPACITY = 200;
    private static final Deque<String> ENTRIES = new ArrayDeque<String>();

    private ProtocolLog() {
    }

    public static synchronized void add(String message) {
        String stamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
        ENTRIES.addLast(stamp + "  " + message);
        while (ENTRIES.size() > CAPACITY) {
            ENTRIES.removeFirst();
        }
    }

    public static synchronized String snapshot() {
        if (ENTRIES.isEmpty()) {
            return "(no protocol events recorded yet)";
        }
        StringBuilder builder = new StringBuilder();
        for (String entry : ENTRIES) {
            builder.append(entry).append('\n');
        }
        return builder.toString();
    }

    public static synchronized void clear() {
        ENTRIES.clear();
    }
}
