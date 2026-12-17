package com.sherook.tvremote;

import com.sherook.tvremote.app.LayoutSpec;
import com.sherook.tvremote.app.SettingsSnapshot;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Settings survive a round trip, and hiding a row reflows the screen without breaking the rest. */
public class SettingsAndLayoutTest {
    @Test
    public void settingsRoundTripThroughStorage() {
        SettingsSnapshot saved = new SettingsSnapshot("light", 0xFF3DA5FF, "Rubik", 5, false, true,
                false, true);
        Map<String, String> stored = saved.toMap();
        // Simulate what a preferences file holds: strings only.
        Map<String, String> reread = new HashMap<String, String>(stored);
        SettingsSnapshot loaded = SettingsSnapshot.fromMap(reread);
        assertEquals("light", loaded.themeId);
        assertEquals(0xFF3DA5FF, loaded.accent);
        assertEquals("Rubik", loaded.font);
        assertEquals(5, loaded.columns);
        assertFalse(loaded.mediaRow);
        assertTrue(loaded.pageDots);
        assertFalse(loaded.channelPill);
        assertTrue(loaded.volumePill);
    }

    @Test
    public void nonsenseValuesFallBackToSomethingUsable() {
        Map<String, String> junk = new HashMap<String, String>();
        junk.put("appearance_columns", "99");
        junk.put("appearance_theme", "");
        SettingsSnapshot loaded = SettingsSnapshot.fromMap(junk);
        assertEquals(6, loaded.columns);
        assertEquals("dark", loaded.themeId);
        assertEquals(SettingsSnapshot.DEFAULT_ACCENT, loaded.accent);
        assertEquals("Inter", loaded.font);

        Map<String, String> broken = new HashMap<String, String>();
        broken.put("appearance_columns", "not a number");
        assertEquals(3, SettingsSnapshot.fromMap(broken).columns);
    }

    @Test
    public void hidingRowsRemovesExactlyThoseRows() {
        SettingsSnapshot all = SettingsSnapshot.defaults();
        List<String> full = LayoutSpec.sections(all);
        assertTrue(full.contains(LayoutSpec.MEDIA_ROW));
        assertTrue(full.contains(LayoutSpec.PAGE_DOTS));

        SettingsSnapshot noMedia = all.withVisibility(false, true, true, true);
        List<String> withoutMedia = LayoutSpec.sections(noMedia);
        assertFalse(withoutMedia.contains(LayoutSpec.MEDIA_ROW));
        assertTrue(withoutMedia.contains(LayoutSpec.PAGE_DOTS));
        assertEquals(full.size() - 1, withoutMedia.size());

        SettingsSnapshot neither = all.withVisibility(false, false, true, true);
        List<String> bare = LayoutSpec.sections(neither);
        assertFalse(bare.contains(LayoutSpec.MEDIA_ROW));
        assertFalse(bare.contains(LayoutSpec.PAGE_DOTS));
        assertEquals("the pager and the bottom row must survive any toggle",
                true, bare.contains(LayoutSpec.PAGER) && bare.contains(LayoutSpec.BOTTOM));
    }

    @Test
    public void everyColumnCountKeepsButtonsTappable() {
        for (int columns = 3; columns <= 6; columns++) {
            for (boolean channel : new boolean[] {true, false}) {
                for (boolean volume : new boolean[] {true, false}) {
                    SettingsSnapshot settings = SettingsSnapshot.defaults()
                            .with("dark", "Inter", columns)
                            .withVisibility(true, true, channel, volume);
                    int size = LayoutSpec.gridButtonDp(411, settings);
                    assertTrue("columns " + columns + " gives " + size + "dp",
                            size >= LayoutSpec.MIN_TOUCH_DP && size <= LayoutSpec.MAX_BUTTON_DP);
                }
            }
            assertTrue("rows must cover six buttons",
                    LayoutSpec.gridRows(columns) * columns >= 6);
        }
    }

    @Test
    public void hidingAPillGivesTheButtonsMoreRoom() {
        SettingsSnapshot withPills = SettingsSnapshot.defaults().with("dark", "Inter", 4);
        SettingsSnapshot noPills = withPills.withVisibility(true, true, false, false);
        assertTrue(LayoutSpec.gridButtonDp(411, noPills) >= LayoutSpec.gridButtonDp(411, withPills));
    }

    /** Every combination of the four visibility switches has to produce a complete screen. */
    @Test
    public void everyVisibilityCombinationBuildsAWholeScreen() {
        for (int bits = 0; bits < 16; bits++) {
            boolean media = (bits & 1) != 0;
            boolean dots = (bits & 2) != 0;
            boolean channel = (bits & 4) != 0;
            boolean volume = (bits & 8) != 0;
            SettingsSnapshot settings = SettingsSnapshot.defaults()
                    .withVisibility(media, dots, channel, volume);
            List<String> sections = LayoutSpec.sections(settings);
            String label = "media=" + media + " dots=" + dots
                    + " channel=" + channel + " volume=" + volume;
            assertEquals(label + " must start with the top bar", LayoutSpec.TOP_BAR, sections.get(0));
            assertEquals(label + " must end with the bottom row",
                    LayoutSpec.BOTTOM, sections.get(sections.size() - 1));
            assertTrue(label + " must keep the pager", sections.contains(LayoutSpec.PAGER));
            assertTrue(label + " must keep the status line", sections.contains(LayoutSpec.STATUS));
            assertEquals(label + " media row", media, sections.contains(LayoutSpec.MEDIA_ROW));
            assertEquals(label + " page dots", dots, sections.contains(LayoutSpec.PAGE_DOTS));
            assertEquals("no section may appear twice in " + label,
                    sections.size(), new java.util.HashSet<String>(sections).size());
            int expected = 4 + (media ? 1 : 0) + (dots ? 1 : 0);
            assertEquals(label, expected, sections.size());
            int size = LayoutSpec.gridButtonDp(411, settings);
            assertTrue(label + " button size " + size,
                    size >= LayoutSpec.MIN_BUTTON_DP && size <= LayoutSpec.MAX_BUTTON_DP);
        }
    }

    /** The surface keeps real side padding, and the grid maths knows about it. */
    @Test
    public void theSurfaceKeepsItsSidePadding() {
        assertTrue("side padding must be visible, not a token 2dp",
                LayoutSpec.SIDE_PADDING_DP >= 20);
        SettingsSnapshot six = SettingsSnapshot.defaults().with("dark", "Inter", 6);
        int columns = LayoutSpec.gridColumns(360, six);
        int size = LayoutSpec.gridButtonDp(360, six);
        int room = LayoutSpec.gridWidthDp(360, six);
        assertTrue("the buttons plus gaps must fit inside the padded width",
                columns * size + (columns - 1) * LayoutSpec.GAP_DP <= room);
    }

    @Test
    public void aNarrowScreenUsesFewerColumnsRatherThanSqueezing() {
        SettingsSnapshot dense = SettingsSnapshot.defaults().with("dark", "Inter", 6);
        int columns = LayoutSpec.gridColumns(320, dense);
        assertTrue("six across cannot fit a 320dp screen with both pills", columns < 6);
        int size = LayoutSpec.gridButtonDp(320, dense);
        int available = LayoutSpec.gridWidthDp(320, dense);
        assertTrue("the grid must fit the width it is given",
                columns * size + (columns - 1) * LayoutSpec.GAP_DP <= available);
        assertTrue("buttons must stay tappable", size >= LayoutSpec.MIN_TOUCH_DP);
    }

    /**
     * Every combination of screen width, button size, column count and pill visibility must fit
     * without clipping: that is the promise the size setting makes.
     */
    @Test
    public void everyButtonSizeFitsOnTheNarrowestScreen() {
        int[] widths = {320, 360, 411, 480};
        String[] sizes = {SettingsSnapshot.SIZE_SMALL, SettingsSnapshot.SIZE_MEDIUM,
                SettingsSnapshot.SIZE_LARGE};
        for (int width : widths) {
            for (String size : sizes) {
                for (int columns = 3; columns <= 6; columns++) {
                    for (boolean channel : new boolean[] {true, false}) {
                        for (boolean volume : new boolean[] {true, false}) {
                            SettingsSnapshot settings = SettingsSnapshot.defaults()
                                    .with("dark", "Inter", columns)
                                    .withSize(size)
                                    .withVisibility(true, true, channel, volume);
                            String label = width + "dp " + size + " " + columns + " columns ch="
                                    + channel + " vol=" + volume;

                            int cols = LayoutSpec.gridColumns(width, settings);
                            int button = LayoutSpec.gridButtonDp(width, settings);
                            int available = LayoutSpec.gridWidthDp(width, settings);
                            assertTrue(label + ": grid is wider than its space",
                                    cols * button + (cols - 1) * LayoutSpec.GAP_DP <= available);
                            assertTrue(label + ": button is " + button + "dp",
                                    button >= 28 && button <= LayoutSpec.MAX_BUTTON_DP);

                            int rows = LayoutSpec.gridRows(width, settings);
                            int needed = rows * button + (rows - 1) * 10 + 16;
                            assertTrue(label + ": grid needs " + needed + "dp of height, has "
                                            + LayoutSpec.bottomRowHeightDp(width, settings),
                                    needed <= LayoutSpec.bottomRowHeightDp(width, settings));

                            int media = LayoutSpec.mediaButtonDp(width, settings);
                            assertTrue(label + ": five media buttons do not fit",
                                    5 * media + 4 * 10 <= width - 2 * LayoutSpec.SIDE_PADDING_DP);
                        }
                    }
                }
            }
        }
    }

    /**
     * The bottom row must sit inside the padded surface: its leftmost and rightmost children may
     * never reach the screen edge, at any size and on any width.
     */
    @Test
    public void theBottomRowSitsInsideThePaddedSurface() {
        int[] widths = {320, 360, 411, 480};
        String[] sizes = {SettingsSnapshot.SIZE_SMALL, SettingsSnapshot.SIZE_MEDIUM,
                SettingsSnapshot.SIZE_LARGE};
        for (int width : widths) {
            for (String size : sizes) {
                for (boolean channel : new boolean[] {true, false}) {
                    for (boolean volume : new boolean[] {true, false}) {
                        SettingsSnapshot settings = SettingsSnapshot.defaults()
                                .withSize(size)
                                .withVisibility(true, true, channel, volume);
                        int[] bounds = LayoutSpec.bottomRowBounds(width);
                        assertEquals("left edge must clear the screen edge by the padding",
                                LayoutSpec.SIDE_PADDING_DP, bounds[0]);
                        assertEquals("right edge must clear the screen edge by the padding",
                                width - LayoutSpec.SIDE_PADDING_DP, bounds[1]);
                        int content = LayoutSpec.bottomRowContentWidthDp(width, settings);
                        assertTrue(width + "dp " + size + ": the bottom row needs " + content
                                        + "dp but only has " + (bounds[1] - bounds[0]) + "dp",
                                content <= bounds[1] - bounds[0]);
                    }
                }
            }
        }
    }

    /** Choosing a bigger size has to actually show up, where the screen has the room. */
    @Test
    public void biggerSizesAreBiggerWhenThereIsRoom() {
        SettingsSnapshot small = SettingsSnapshot.defaults().with("dark", "Inter", 3)
                .withSize(SettingsSnapshot.SIZE_SMALL);
        SettingsSnapshot large = SettingsSnapshot.defaults().with("dark", "Inter", 3)
                .withSize(SettingsSnapshot.SIZE_LARGE);
        assertTrue("large must be bigger than small at 411dp",
                LayoutSpec.gridButtonDp(411, large) > LayoutSpec.gridButtonDp(411, small));
        assertTrue("large must be bigger than small at 411dp",
                LayoutSpec.mediaButtonDp(411, large) > LayoutSpec.mediaButtonDp(411, small));
        assertTrue("the pills grow with the size",
                LayoutSpec.pillWidthDp(SettingsSnapshot.SIZE_LARGE)
                        > LayoutSpec.pillWidthDp(SettingsSnapshot.SIZE_SMALL));
    }

    @Test
    public void theWholeColumnFitsTheScreen() {
        // The volume pill ran off the bottom edge of a real phone. Every row the screen can show is
        // budgeted here, so no aspect ratio can push a control past the edge.
        com.sherook.tvremote.app.SettingsSnapshot settings =
                com.sherook.tvremote.app.SettingsSnapshot.defaults();
        int[][] screens = {{360, 640}, {360, 720}, {411, 892}, {411, 731}, {480, 800}};
        for (int[] screen : screens) {
            int width = screen[0];
            int height = screen[1];
            int bottom = com.sherook.tvremote.app.LayoutSpec.bottomRowHeightDp(width, height, settings);
            int ring = com.sherook.tvremote.app.LayoutSpec.ringSizeDp(width, height, settings);
            int fixed = com.sherook.tvremote.app.LayoutSpec.TOP_BAR_DP
                    + com.sherook.tvremote.app.LayoutSpec.STATUS_DP
                    + com.sherook.tvremote.app.LayoutSpec.OUTER_PADDING_DP
                    + bottom;
            if (settings.mediaRow) {
                fixed += com.sherook.tvremote.app.LayoutSpec.mediaRowHeightDp(width, settings);
            }
            if (settings.pageDots) {
                fixed += com.sherook.tvremote.app.LayoutSpec.PAGE_DOTS_DP;
            }
            assertTrue("the column must fit " + width + "x" + height + " (needs "
                    + (fixed + ring) + ")", fixed + ring <= height);
            int pill = com.sherook.tvremote.app.LayoutSpec.pillHeightDp(bottom,
                    settings.buttonSize);
            assertTrue("a pill must fit its row on " + width + "x" + height,
                    pill + 28 <= bottom);
            int button = com.sherook.tvremote.app.LayoutSpec.gridButtonDp(width, bottom, settings);
            assertTrue("a grid button must stay tappable on " + width + "x" + height,
                    button >= 26);
        }
    }
}
