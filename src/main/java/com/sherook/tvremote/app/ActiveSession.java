package com.sherook.tvremote.app;

/** The one live session, so a diagnostic screen can reach the same object the remote uses. */
public final class ActiveSession {
    private static volatile RemoteSession current;

    private ActiveSession() {
    }

    public static void set(RemoteSession session) {
        current = session;
    }

    public static RemoteSession get() {
        return current;
    }
}
