package com.sherook.tvremote.app;

/**
 * How long a discovery scan may look busy before the screen admits it found nothing.
 *
 * <p>Kept out of the activity so the bound is a tested fact rather than a number buried in a view:
 * a scan that has found nothing for {@link #TIMEOUT_MS} is over, even while the underlying mDNS
 * listener keeps running and can still report a TV later.
 */
public final class ScanWindow {
    public static final long TIMEOUT_MS = 10000;

    private long startedAt = -1;
    private boolean foundAny;

    /** Starts a new window at {@code now} (any monotonic millisecond clock). */
    public void start(long now) {
        startedAt = now;
        foundAny = false;
    }

    /** Records what a scan update contained; one device is enough to end the empty state. */
    public void onDevices(int count) {
        if (count > 0) {
            foundAny = true;
        }
    }

    public boolean foundAny() {
        return foundAny;
    }

    /** True once the window has run out with nothing found. */
    public boolean expired(long now) {
        return startedAt >= 0 && !foundAny && now - startedAt >= TIMEOUT_MS;
    }

    /** Stops the window, for a scan that was cancelled. */
    public void stop() {
        startedAt = -1;
        foundAny = false;
    }
}
