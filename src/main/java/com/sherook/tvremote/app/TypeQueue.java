package com.sherook.tvremote.app;

/**
 * Turns typing into TV text without waiting for a send button.
 *
 * <p>Every character is meant to reach the TV as it is typed. When keys arrive faster than the
 * socket can take them, the ones that pile up are merged into one send instead of being dropped, and
 * the queue remembers what is still owed so Enter can flush it.
 */
public final class TypeQueue {
    private final StringBuilder pending = new StringBuilder();
    private boolean inFlight;

    /**
     * Text to send right now, or null when something else is already on its way.
     *
     * <p>Synchronized because characters arrive on the UI thread and the send results come back on
     * the typing thread; before this, two threads could interleave inside the builder.
     */
    public synchronized String enqueue(String text) {
        if (text == null || text.length() == 0) {
            return null;
        }
        pending.append(text);
        if (inFlight) {
            return null;
        }
        inFlight = true;
        String now = pending.toString();
        pending.setLength(0);
        return now;
    }

    /** Called when the send that was handed out has finished. Returns text owed, or null. */
    public synchronized String sent() {
        if (pending.length() == 0) {
            inFlight = false;
            return null;
        }
        String next = pending.toString();
        pending.setLength(0);
        return next;
    }

    /**
     * The send that was handed out failed.
     *
     * <p>Only {@link #sent()} used to clear the in-flight flag, so one failed send left the queue
     * permanently in flight: every later character was merged into the pending text and nothing was
     * ever handed out again. The text owed is kept, so the next enqueue sends it.
     */
    public synchronized void failed() {
        inFlight = false;
    }

    /** Everything still owed, for Enter: the caller sends it before the key. */
    public synchronized String flush() {
        if (pending.length() == 0) {
            return null;
        }
        String all = pending.toString();
        pending.setLength(0);
        // The flushed text is now on its way, so nothing else goes out until sent() is called.
        inFlight = true;
        return all;
    }

    public synchronized boolean isEmpty() {
        return pending.length() == 0 && !inFlight;
    }

    public synchronized void reset() {
        pending.setLength(0);
        inFlight = false;
    }
}
