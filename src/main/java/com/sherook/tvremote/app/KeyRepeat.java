package com.sherook.tvremote.app;

/**
 * Repeating a held key: one press at once, then faster and faster while the finger stays down.
 *
 * <p>A D-pad that sends a single step per press makes a long list crawl. This schedules the repeats
 * with acceleration, stops the moment the key is released or cancelled, and never leaves a trailing
 * repeat behind. Kept free of Android so the schedule can be checked without a screen.
 */
public final class KeyRepeat {
    /** How long the finger must stay down before the repeats start. */
    public static final long HOLD_MS = 400;
    /** The gaps between repeats: two slow ones, then faster, then fastest. */
    private static final long[] INTERVALS_MS = {150, 150, 100, 100, 70};

    private long firstRepeatAt;
    private long nextRepeatAt;
    private int repeats;
    private boolean active;
    private boolean cancelled;

    /** Starts a hold. Returns true when this is the first press for this hold. */
    public boolean start(long now) {
        if (active) {
            return false;
        }
        active = true;
        cancelled = false;
        repeats = 0;
        firstRepeatAt = now + HOLD_MS;
        nextRepeatAt = firstRepeatAt;
        return true;
    }

    /** True when a repeat is due now; the caller sends one key and calls this again later. */
    public boolean due(long now) {
        if (!active || cancelled || now < nextRepeatAt) {
            return false;
        }
        repeats++;
        nextRepeatAt = now + intervalFor(repeats);
        return true;
    }

    /** How long to wait before the repeat after {@code repeatIndex} repeats. */
    public static long intervalFor(int repeatIndex) {
        int index = Math.min(Math.max(repeatIndex - 1, 0), INTERVALS_MS.length - 1);
        return INTERVALS_MS[index];
    }

    /** The finger lifted: no more repeats, ever, for this hold. */
    public void release() {
        active = false;
        cancelled = false;
        repeats = 0;
    }

    /** The touch was cancelled or the screen lost focus: stop without a trailing repeat. */
    public void cancel() {
        active = false;
        cancelled = true;
        repeats = 0;
    }

    public boolean isActive() {
        return active && !cancelled;
    }

    public int repeatsSent() {
        return repeats;
    }
}
