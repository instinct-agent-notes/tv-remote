package com.sherook.tvremote.app;

import java.util.ArrayList;
import java.util.List;

/**
 * What the screen shows, and how big everything on it is.
 *
 * <p>Kept apart from the views so the reflow can be checked without a screen: hiding a row must
 * remove exactly that row, and every button size here is clamped to what the narrowest supported
 * screen can actually hold.
 */
public final class LayoutSpec {
    public static final String TOP_BAR = "top";
    public static final String MEDIA_ROW = "media";
    public static final String PAGER = "pager";
    public static final String PAGE_DOTS = "dots";
    public static final String STATUS = "status";
    public static final String BOTTOM = "bottom";

    /** Real side padding for the remote's own controls, so nothing sits on the screen edge. */
    public static final int SIDE_PADDING_DP = 24;

    /** The same inset everywhere in the app: one value, so no screen can drift. */
    public static final int CONTENT_PADDING_DP = SIDE_PADDING_DP;

    public static final int MIN_BUTTON_DP = 40;
    public static final int MAX_BUTTON_DP = 62;
    /** The smallest a button may get and still be a comfortable target. */
    public static final int MIN_TOUCH_DP = 38;

    public static final int GAP_DP = 8;
    public static final int BOTTOM_ROW_MIN_DP = 196;

    /** The fixed rows above and below the ring, in dp, so the whole column can be budgeted. */
    public static final int TOP_BAR_DP = 56;
    /** Two lines: a status message may wrap, and clipping it is worse than a taller row. */
    public static final int STATUS_DP = 40;
    public static final int PAGE_DOTS_DP = 40;
    /** The outer padding, top and bottom together. */
    public static final int OUTER_PADDING_DP = 24;
    public static final int RING_MIN_DP = 140;
    public static final int RING_MAX_DP = 340;

    private LayoutSpec() {
    }

    /** The rows to build, top to bottom. */
    public static List<String> sections(SettingsSnapshot settings) {
        List<String> sections = new ArrayList<String>();
        sections.add(TOP_BAR);
        if (settings.mediaRow) {
            sections.add(MEDIA_ROW);
        }
        sections.add(PAGER);
        if (settings.pageDots) {
            sections.add(PAGE_DOTS);
        }
        sections.add(STATUS);
        sections.add(BOTTOM);
        return sections;
    }

    // ------------------------------------------------------------------ sizes

    /** The chosen button size, before the screen has its say. */
    public static int sizeDp(String size) {
        if (SettingsSnapshot.SIZE_SMALL.equals(size)) {
            return 44;
        }
        if (SettingsSnapshot.SIZE_LARGE.equals(size)) {
            return 58;
        }
        return 50;
    }

    public static int pillWidthDp(String size) {
        if (SettingsSnapshot.SIZE_SMALL.equals(size)) {
            return 48;
        }
        if (SettingsSnapshot.SIZE_LARGE.equals(size)) {
            return 62;
        }
        return 56;
    }

    public static int pillHeightDp(String size) {
        if (SettingsSnapshot.SIZE_SMALL.equals(size)) {
            return 152;
        }
        if (SettingsSnapshot.SIZE_LARGE.equals(size)) {
            return 186;
        }
        return 172;
    }

    /** The width the bottom grid gets once the side padding and the pills have taken theirs. */
    public static int gridWidthDp(int screenWidthDp, SettingsSnapshot settings) {
        int available = screenWidthDp - 2 * SIDE_PADDING_DP;
        int pill = pillWidthDp(settings.buttonSize);
        if (settings.channelPill) {
            available -= pill + 20;
        }
        if (settings.volumePill) {
            available -= pill + 20;
        }
        return Math.max(available, 2 * (MIN_TOUCH_DP + GAP_DP));
    }

    /**
     * How many buttons actually fit in a row.
     *
     * <p>The setting is a wish; this is the answer. Six across on a 320dp screen with both pills
     * cannot hold tappable buttons, so the grid uses fewer columns and more rows instead of
     * squeezing or clipping.
     */
    public static int gridColumns(int screenWidthDp, SettingsSnapshot settings) {
        int available = gridWidthDp(screenWidthDp, settings);
        int wanted = Math.max(3, Math.min(6, settings.columns));
        int fits = (available + GAP_DP) / (MIN_TOUCH_DP + GAP_DP);
        return Math.max(2, Math.min(wanted, fits));
    }

    /** The size of one round button in the bottom grid: the chosen size, capped by what fits. */
    public static int gridButtonDp(int screenWidthDp, SettingsSnapshot settings) {
        int available = gridWidthDp(screenWidthDp, settings);
        int columns = gridColumns(screenWidthDp, settings);
        int fits = (available - (columns - 1) * GAP_DP) / columns;
        int size = Math.min(sizeDp(settings.buttonSize), fits);
        return Math.max(28, Math.min(MAX_BUTTON_DP, size));
    }

    /** How many rows the six bottom buttons need at the column count that actually fits. */
    public static int gridRows(int screenWidthDp, SettingsSnapshot settings) {
        int columns = gridColumns(screenWidthDp, settings);
        return (6 + columns - 1) / columns;
    }

    /** The height the bottom row needs for its grid at this size. */
    public static int bottomRowHeightDp(int screenWidthDp, SettingsSnapshot settings) {
        int size = gridButtonDp(screenWidthDp, settings);
        int rows = gridRows(screenWidthDp, settings);
        int grid = rows * size + (rows - 1) * 10 + 16;
        int pills = pillHeightDp(settings.buttonSize) + 28;
        return Math.max(BOTTOM_ROW_MIN_DP, Math.max(grid, pills));
    }

    /**
     * The bottom row's height on a screen of this height.
     *
     * <p>A short screen cannot give the row its full wish without pushing the volume pill past the
     * bottom edge, which is what a real phone did. The row is capped at a share of the screen and the
     * pills inside it shrink with it; the ring above takes what is left.
     */
    public static int bottomRowHeightDp(int screenWidthDp, int screenHeightDp,
            SettingsSnapshot settings) {
        int desired = bottomRowHeightDp(screenWidthDp, settings);
        int budget = Math.max(140, Math.round(screenHeightDp * 0.40f));
        return Math.min(desired, budget);
    }

    /** A pill never grows past its row: the row's height minus its own margins. */
    public static int pillHeightDp(int rowHeightDp, String size) {
        return Math.max(96, Math.min(pillHeightDp(size), rowHeightDp - 28));
    }

    /**
     * The size of one bottom-grid button on a screen of this height, so the rows fit the row.
     *
     * <p>The width decides the size first; this only ever shrinks it, never grows it.
     */
    public static int gridButtonDp(int screenWidthDp, int rowHeightDp, SettingsSnapshot settings) {
        int byWidth = gridButtonDp(screenWidthDp, settings);
        int rows = gridRows(screenWidthDp, settings);
        int byHeight = (rowHeightDp - 16 - (rows - 1) * 10) / Math.max(1, rows);
        return Math.max(26, Math.min(byWidth, byHeight));
    }

    /**
     * The D-pad ring, sized so the whole column fits the screen.
     *
     * <p>This is the one place that answers "how much room is left", so the status line, the bottom
     * row and the ring cannot each claim the same pixels.
     */
    public static int ringSizeDp(int screenWidthDp, int screenHeightDp, SettingsSnapshot settings) {
        int fixed = TOP_BAR_DP + STATUS_DP + OUTER_PADDING_DP
                + bottomRowHeightDp(screenWidthDp, screenHeightDp, settings);
        if (settings.mediaRow) {
            fixed += mediaRowHeightDp(screenWidthDp, settings);
        }
        if (settings.pageDots) {
            fixed += PAGE_DOTS_DP;
        }
        int available = screenHeightDp - fixed;
        int byWidth = screenWidthDp - 2 * SIDE_PADDING_DP - 16;
        return Math.max(RING_MIN_DP, Math.min(RING_MAX_DP, Math.min(available, byWidth)));
    }

    /** Where the bottom row's content may start and end on screen, in dp. */
    public static int[] bottomRowBounds(int screenWidthDp) {
        return new int[] {SIDE_PADDING_DP, screenWidthDp - SIDE_PADDING_DP};
    }

    /** The width the bottom row's children actually take: both pills, their gaps and the grid. */
    public static int bottomRowContentWidthDp(int screenWidthDp, SettingsSnapshot settings) {
        int total = gridWidthDp(screenWidthDp, settings);
        int pill = pillWidthDp(settings.buttonSize);
        if (settings.channelPill) {
            total += pill + 20;
        }
        if (settings.volumePill) {
            total += pill + 20;
        }
        return total;
    }

    /** The media buttons, capped by the width so five of them always fit. */
    public static int mediaButtonDp(int screenWidthDp, SettingsSnapshot settings) {
        int available = screenWidthDp - 2 * SIDE_PADDING_DP;
        int fits = (available - 4 * 10) / 5;
        return Math.max(36, Math.min(sizeDp(settings.buttonSize), fits));
    }

    public static int mediaRowHeightDp(int screenWidthDp, SettingsSnapshot settings) {
        return mediaButtonDp(screenWidthDp, settings) + 16;
    }

    /** How many rows the six bottom buttons need at a given column count. */
    public static int gridRows(int columns) {
        int perRow = Math.max(3, Math.min(6, columns));
        return (6 + perRow - 1) / perRow;
    }
}
