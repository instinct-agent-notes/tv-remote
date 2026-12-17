package com.sherook.tvremote.app;

/**
 * The TV's IME counters, which is what makes typing land.
 *
 * <p>Android TV's input method is counter based: the set sends an edit carrying an {@code ime_counter}
 * and a {@code field_counter}, and it drops any injection whose counters do not match what it last
 * sent - silently. Sending from zero and never reading the set's message is why typed text never
 * appeared. This keeps the counters, decides whether a message belongs to the field in use, and hands
 * out the next counter for each injection.
 */
public final class ImeState {
    private int imeCounter;
    private int fieldCounter;
    private boolean known;

    /** Records what the TV sent. Returns true when this is the field currently in use. */
    public boolean accept(int imeCounter, int fieldCounter) {
        if (!known) {
            this.imeCounter = imeCounter;
            this.fieldCounter = fieldCounter;
            known = true;
            return true;
        }
        if (fieldCounter != this.fieldCounter) {
            // A different field: the TV has moved on, so follow it rather than dropping text.
            this.fieldCounter = fieldCounter;
            this.imeCounter = imeCounter;
            return true;
        }
        if (imeCounter < this.imeCounter) {
            // An older edit arriving late: answering it would move the counters backwards.
            return false;
        }
        this.imeCounter = imeCounter;
        return true;
    }

    /** The counter to send with the next injection, after the TV's last one. */
    public int nextImeCounter() {
        return ++imeCounter;
    }

    public int fieldCounter() {
        return fieldCounter;
    }

    public int imeCounter() {
        return imeCounter;
    }

    public boolean known() {
        return known;
    }

    public void reset() {
        imeCounter = 0;
        fieldCounter = 0;
        known = false;
    }
}
