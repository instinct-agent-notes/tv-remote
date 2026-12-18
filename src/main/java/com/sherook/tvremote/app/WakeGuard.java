package com.sherook.tvremote.app;

/**
 * One wake attempt at a time, for presses only.
 *
 * <p>A second press while a wake the person started is running used to fire a whole second packet
 * set at a set that was already coming up. Only that case is refused. The app's own background
 * attempt never takes this guard and never blocks a press: in 1.2.9 it did, and a press during the
 * app's own connect did nothing at all.
 */
public final class WakeGuard {
    private volatile boolean userWakeRunning;

    /**
     * @param userInitiated true when a person pressed the power button or the device-list wake
     * @return false only when a press arrives while another press's wake is still running
     */
    public boolean begin(boolean userInitiated) {
        if (!userInitiated) {
            // The app's own attempt: it neither blocks anything nor holds the guard.
            return true;
        }
        synchronized (this) {
            if (userWakeRunning) {
                return false;
            }
            userWakeRunning = true;
            return true;
        }
    }

    /** True while a wake the person started is still running. */
    public boolean isActive() {
        return userWakeRunning;
    }

    /** Releases the press's attempt: the TV came up, or the attempt ended. */
    public void end() {
        synchronized (this) {
            userWakeRunning = false;
        }
    }
}
