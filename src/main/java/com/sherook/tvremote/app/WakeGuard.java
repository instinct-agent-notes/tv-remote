package com.sherook.tvremote.app;

/**
 * One wake attempt at a time.
 *
 * <p>A second press while a wake is running used to fire a whole second packet set at a set that was
 * already coming up. The button asks this first, and the attempt that gets it holds it until the TV
 * is READY or the attempt has finished with its plain sentence.
 */
public final class WakeGuard {
    private volatile boolean active;

    /** Takes the attempt. False means one is already running and nothing should be sent. */
    public boolean begin() {
        synchronized (this) {
            if (active) {
                return false;
            }
            active = true;
            return true;
        }
    }

    public boolean isActive() {
        return active;
    }

    /** Releases the attempt: the TV came up, or the attempt ended. */
    public void end() {
        synchronized (this) {
            active = false;
        }
    }
}
