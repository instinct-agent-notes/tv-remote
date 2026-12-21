package com.sherook.tvremote.app;

/**
 * Decides when the typing sheet may open by itself.
 *
 * <p>The TV announces a text field whenever one gains focus, and it also re-announces whatever field
 * it already has the moment a session comes up. That snapshot is not a request: opening the sheet on
 * it means the sheet appears when he returns to the app with nothing on the TV asking for text. So a
 * session (and every resume) starts primed-off: the first announcement is recorded as the known
 * field and nothing opens. After that only a real change opens it, never the same field twice, and
 * never a field he closed.
 */
public final class ImeSheetPolicy {

    /** The field the TV last reported, as far as this session knows. */
    private String knownField;
    /** False until the first announcement of a session has been seen and recorded. */
    private boolean primed;
    /** The TV said the field is gone, so the next one is a new field even if it has the same name. */
    private boolean fieldGone;
    /** The field the person closed the sheet for. */
    private String suppressedField;
    private boolean openedForField;
    private String openedField;
    /** True once a key has been pressed in this session: the person is driving, not the TV. */
    private boolean armed;

    /**
     * A new session, or the app coming back to the front.
     *
     * <p>Whatever the TV says next is a snapshot of what it already has, not a request.
     */
    public void onSessionReady() {
        primed = false;
        armed = false;
        knownField = null;
        fieldGone = false;
        suppressedField = null;
        openedForField = false;
        openedField = null;
    }

    /** A key press in this session: from here on a field the TV reports is a real request. */
    public void onUserKey() {
        armed = true;
    }

    /**
     * Whether to open the sheet for this announcement.
     *
     * @param fieldKey   what the TV calls the field (its label, or a placeholder)
     * @param canOpenNow the activity is in front, focused, and has no other dialog showing
     */
    public boolean shouldOpen(String fieldKey, boolean canOpenNow) {
        if (fieldKey == null) {
            return false;
        }
        if (!primed) {
            // The snapshot a session starts with: remember it, open nothing.
            primed = true;
            knownField = fieldKey;
            fieldGone = false;
            return false;
        }
        if (!armed) {
            // Before he presses anything, announcements are the set describing itself.
            knownField = fieldKey;
            fieldGone = false;
            return false;
        }
        boolean changed = fieldGone || !fieldKey.equals(knownField);
        knownField = fieldKey;
        fieldGone = false;
        if (!changed || !canOpenNow) {
            return false;
        }
        if (openedForField && fieldKey.equals(openedField)) {
            return false;
        }
        if (fieldKey.equals(suppressedField)) {
            return false;
        }
        openedForField = true;
        openedField = fieldKey;
        return true;
    }

    /**
     * Whether to open the sheet because the TV asked to show a text field (field 22).
     *
     * <p>This is the set saying "a field wants text now", so it opens regardless of whether the
     * field looks like the one already known. It still waits for a key press in this session: a
     * show request that arrives with the session snapshot is the set describing itself.
     */
    public boolean shouldOpenForShowRequest(String fieldKey, boolean canOpenNow) {
        if (fieldKey == null || !canOpenNow || !armed) {
            return false;
        }
        if (openedForField && fieldKey.equals(openedField)) {
            return false;
        }
        if (fieldKey.equals(suppressedField)) {
            return false;
        }
        openedForField = true;
        openedField = fieldKey;
        knownField = fieldKey;
        fieldGone = false;
        return true;
    }

    /** The sheet went away: opened by us or by the person, it stays away for that field. */
    public void onSheetClosed(String fieldKey) {
        if (fieldKey != null) {
            suppressedField = fieldKey;
        }
        openedForField = false;
        openedField = null;
    }

    /** The TV says the field is gone: the next field is a new one, even with the same name. */
    public void onFieldClosed() {
        fieldGone = true;
        knownField = null;
        suppressedField = null;
        openedForField = false;
        openedField = null;
    }
}
