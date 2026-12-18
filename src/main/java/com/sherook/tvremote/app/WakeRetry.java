package com.sherook.tvremote.app;

/**
 * The decision the wake sequence makes on every pass: keep waiting, ask for a connection, or stop.
 *
 * <p>The one rule that matters here is the first line: the moment the TV is READY the sequence is
 * over. Asking for a connection after that closes the session that just succeeded and starts the
 * whole wake again, which is what 1.2.8 did four seconds after the set had already come up.
 */
public final class WakeRetry {
    private WakeRetry() {
    }

    public enum Step {
        WAIT,
        CONNECT,
        STOP
    }

    /**
     * @param ready      the session is READY: nothing more to do, ever
     * @param connecting an attempt is in flight: wait, do not pile another on top
     * @param elapsedMs  milliseconds since the wake packet was sent
     * @param windowMs   how long the sequence may run
     */
    public static Step step(boolean ready, boolean connecting, long elapsedMs, long windowMs) {
        if (ready) {
            return Step.STOP;
        }
        if (elapsedMs >= windowMs) {
            return Step.STOP;
        }
        if (connecting) {
            return Step.WAIT;
        }
        return Step.CONNECT;
    }
}
