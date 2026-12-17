package com.sherook.tvremote.net;

/**
 * A hook the protocol layer writes to, so it can stay free of Android classes and still be
 * testable on a plain JVM. The app installs a sink that keeps the last 200 events.
 */
public final class ProtoLog {
    public interface Sink {
        void add(String message);
    }

    private static volatile Sink sink;

    private ProtoLog() {
    }

    public static void setSink(Sink value) {
        sink = value;
    }

    public static void add(String message) {
        Sink current = sink;
        if (current != null) {
            current.add(message);
        }
    }
}
