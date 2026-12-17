package com.sherook.tvremote.app;

/**
 * What the power button and the TV list do, given the state of the session.
 *
 * <p>The button used to send a key and hope: with no session it asked the connection for a key press
 * it could not deliver, and nothing was sent at all. The rule is simple and lives here so it can be
 * tested without a screen or a socket.
 */
public final class WakePolicy {
    public enum Action {
        /** A live session: send the key. */
        SEND_KEY,
        /** No live session but a MAC to aim at: send the magic packet and wait. */
        WAKE,
        /** Nothing to wake with: tell the user what is missing. */
        EXPLAIN
    }

    private WakePolicy() {
    }

    /**
     * @param sessionReady true only when the handshake finished and keys can be sent
     * @param hasUsableMac true when the stored MAC is a real one
     * @param wakeEnabled  the user's wake-on-LAN setting
     */
    public static Action decide(boolean sessionReady, boolean hasUsableMac, boolean wakeEnabled) {
        if (sessionReady) {
            return Action.SEND_KEY;
        }
        if (wakeEnabled && hasUsableMac) {
            return Action.WAKE;
        }
        return Action.EXPLAIN;
    }
}
