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

    /** Text to send right now, or null when something else is already on its way. */
    public String enqueue(String text) {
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
    public String sent() {
        if (pending.length() == 0) {
            inFlight = false;
            return null;
        }
        String next = pending.toString();
        pending.setLength(0);
        return next;
    }

    /** Everything still owed, for Enter: the caller sends it before the key. */
    public String flush() {
        if (pending.length() == 0) {
            return null;
        }
        String all = pending.toString();
        pending.setLength(0);
        // The flushed text is now on its way, so nothing else goes out until sent() is called.
        inFlight = true;
        return all;
    }

    public boolean isEmpty() {
        return pending.length() == 0 && !inFlight;
    }

    public void reset() {
        pending.setLength(0);
        inFlight = false;
    }
}
