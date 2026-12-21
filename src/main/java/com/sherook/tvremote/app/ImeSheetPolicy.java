package com.sherook.tvremote.app;

/**
 * Decides when the typing sheet may open by itself.
 *
 * <p>The TV announces a text field whenever one gains focus, which on a set happens often: opening
 * a search box, moving between fields, an app restoring itself. A sheet that pops up on every one of
 * those is worse than one the person opens, so this keeps three rules: never while the app is not in
 * front, never while something else in the app is already asking for attention, and never again for
 * the same field once the person has closed it.
 */
public final class ImeSheetPolicy {

    /** The field the person closed the sheet for, or null when nothing is suppressed. */
    private String suppressedField;
    /** True while the sheet is open because this policy asked for it. */
    private boolean openedForField;
    private String openedField;

    /**
     * Whether to open the sheet now.
     *
     * @param fieldKey     what the TV says this field is (its label, or a placeholder)
     * @param canOpenNow   the activity is in front, focused, and has no other dialog showing
     */
    public boolean shouldOpen(String fieldKey, boolean canOpenNow) {
        if (!canOpenNow) {
            return false;
        }
        if (fieldKey == null) {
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

    /** The sheet went away: opened by us or by the person, it is gone until the field changes. */
    public void onSheetClosed(String fieldKey) {
        if (fieldKey != null) {
            suppressedField = fieldKey;
        }
        openedForField = false;
        openedField = null;
    }

    /** The TV says the field is gone: the next field may open the sheet again. */
    public void onFieldClosed() {
        suppressedField = null;
        openedForField = false;
        openedField = null;
    }

    /** True while a sheet this policy opened is still up. */
    public boolean isOpenFor(String fieldKey) {
        return openedForField && fieldKey != null && fieldKey.equals(openedField);
    }
}
