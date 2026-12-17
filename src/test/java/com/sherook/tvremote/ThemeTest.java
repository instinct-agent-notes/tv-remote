package com.sherook.tvremote;

import com.sherook.tvremote.ui.Theme;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Both themes stay readable, and every accent carries legible ink. */
public class ThemeTest {
    @Test
    public void everyThemeKeepsTextReadable() {
        for (Theme theme : Theme.ALL) {
            double onBackground = Theme.contrast(theme.text, theme.background);
            assertTrue(theme.id + ": text on background is only " + round(onBackground),
                    onBackground >= 4.5);
            double dimOnBackground = Theme.contrast(theme.textDim, theme.background);
            assertTrue(theme.id + ": dim text on background is only " + round(dimOnBackground),
                    dimOnBackground >= 3.0);
            double borderOnBackground = Theme.contrast(theme.border, theme.background);
            assertTrue(theme.id + ": border is invisible (" + round(borderOnBackground) + ")",
                    borderOnBackground >= 1.2);
            double surfaceOnBackground = Theme.contrast(theme.surface, theme.background);
            double borderOnSurface = Theme.contrast(theme.border, theme.surface);
            assertTrue(theme.id + ": button fill and border both fail to separate it",
                    surfaceOnBackground >= 1.15 || borderOnSurface >= 1.15);
        }
    }

    /** No accent may leave its own text or glyphs unreadable, on either theme. */
    @Test
    public void everyAccentCarriesLegibleInk() {
        int[] extras = {Theme.DEFAULT_ACCENT, 0xFF000000, 0xFFFFFFFF, 0xFF7F00FF, 0xFF00B8D4,
                0xFF123456};
        for (int accent : extras) {
            for (Theme theme : Theme.ALL) {
                int shown = Theme.accentFor(accent, theme);
                double ink = Theme.contrast(Theme.onColorFor(shown), shown);
                assertTrue("accent " + hex(accent) + " on " + theme.id + " ink is only "
                        + round(ink), ink >= 4.5);
                double onBackground = Theme.contrast(shown, theme.background);
                assertTrue("accent " + hex(accent) + " on " + theme.id + " is only "
                        + round(onBackground), onBackground >= 3.0);
            }
        }
    }

    /** The named accents have to be usable as they come. */
    @Test
    public void theNamedAccentsAreAllUsable() {
        for (int i = 0; i < Theme.ACCENTS.length; i++) {
            for (Theme theme : Theme.ALL) {
                int shown = Theme.accentFor(Theme.ACCENTS[i], theme);
                double ink = Theme.contrast(Theme.onColorFor(shown), shown);
                assertTrue(Theme.ACCENT_NAMES[i] + " ink on " + theme.id + " is only " + round(ink),
                        ink >= 4.5);
                assertTrue(Theme.ACCENT_NAMES[i] + " is invisible on " + theme.id,
                        Theme.contrast(shown, theme.background) >= 3.0);
            }
        }
    }

    /**
     * The buttons and the large D-pad circle have to read as surfaces, not as holes: each theme's
     * fill sits a visible step above its background, the border a further step above the fill, and
     * the pressed fill a clear step away again.
     */
    @Test
    public void buttonsAndTheDpadCircleSitClearlyAboveTheirBackground() {
        for (Theme theme : Theme.ALL) {
            double fill = Theme.contrast(theme.buttonFill(), theme.background);
            double minimumFill = theme.light ? 1.10 : 1.28;
            assertTrue(theme.id + ": button fill is only " + round(fill) + " against the background",
                    fill >= minimumFill);
            double border = Theme.contrast(theme.border, theme.buttonFill());
            assertTrue(theme.id + ": the button border is only " + round(border) + " against the fill",
                    border >= 1.15);
            double pressed = Theme.contrast(theme.buttonPressed(), theme.buttonFill());
            assertTrue(theme.id + ": the pressed state is only " + round(pressed) + " from the fill",
                    pressed >= 1.10);
            assertEquals(theme.id + ": the D-pad circle must share the button fill",
                    theme.buttonFill(), theme.dpadFill());
            double dpad = Theme.contrast(theme.dpadFill(), theme.background);
            assertTrue(theme.id + ": the D-pad circle is only " + round(dpad) + " from the background",
                    dpad >= minimumFill);
        }
    }

    /** The dark theme is the one he looks at: hold it to the exact values he asked for. */
    @Test
    public void darkThemeUsesTheAgreedGreys() {
        assertEquals(0xFF0A0A0A, Theme.DARK.background);
        assertEquals(0xFF262626, Theme.DARK.buttonFill());
        assertEquals(0xFF262626, Theme.DARK.dpadFill());
        assertEquals(0xFF3A3A3A, Theme.DARK.border);
        assertEquals(0xFF323232, Theme.DARK.buttonPressed());
    }

    /** The whites are pulled back from pure white, and stay readable. */
    @Test
    public void textIsOffWhiteNotPureWhite() {
        int text = Theme.DARK.text;
        assertTrue("dark theme text must not be pure white", text != 0xFFFFFFFF);
        assertTrue("the glyphs must read as light grey, not white",
                ((text >> 16) & 0xFF) <= 0xD2);
        assertTrue("light grey must still be legible", Theme.contrast(text, 0xFF000000) > 11);
        assertTrue("light grey must stay readable on the fill",
                Theme.contrast(text, Theme.DARK.surface) >= 8.5);
    }

    @Test
    public void lookupFallsBackToTheDefault() {
        assertEquals(Theme.DARK, Theme.byId("dark"));
        assertEquals(Theme.LIGHT, Theme.byId("light"));
        assertEquals(Theme.DARK, Theme.byId("does-not-exist"));
        // Older builds stored an accent name where the theme now lives.
        assertEquals(Theme.DARK, Theme.byId("blue"));
        assertTrue(Theme.isLegacyId("blue"));
    }

    private static String hex(int color) {
        return String.format("#%06X", 0xFFFFFF & color);
    }

    private static String round(double value) {
        return String.valueOf(Math.round(value * 100) / 100.0);
    }
}
