package com.sherook.tvremote.ui;

/**
 * The two surfaces: dark and light.
 *
 * <p>The accent colour is not part of a theme. It is a separate setting ({@link
 * com.sherook.tvremote.app.Appearance#accent()}), and the colour that sits on top of an accent fill
 * is chosen by contrast rather than assumed to be white.
 */
public final class Theme {
    public final String id;
    public final String label;
    public final int background;
    public final int surface;
    public final int surfaceRaised;
    public final int border;
    public final int text;
    public final int textDim;
    public final boolean light;

    public Theme(String id, String label, int background, int surface, int surfaceRaised, int border,
            int text, int textDim, boolean light) {
        this.id = id;
        this.label = label;
        this.background = background;
        this.surface = surface;
        this.surfaceRaised = surfaceRaised;
        this.border = border;
        this.text = text;
        this.textDim = textDim;
        this.light = light;
    }

    public static final Theme DARK = new Theme("dark", "Dark",
            0xFF0A0A0A, 0xFF262626, 0xFF303030, 0xFF3A3A3A,
            0xFFCCCCCC, 0xFF9A9A9A, false);

    public static final Theme LIGHT = new Theme("light", "Light",
            0xFFF5F5F3, 0xFFE8E8E4, 0xFFFFFFFF, 0xFFC9C9C4,
            0xFF121212, 0xFF6B6B6B, true);

    public static final Theme[] ALL = {DARK, LIGHT};

    /** The accent is its own setting: these are the named choices, plus any colour from the picker. */
    public static final int DEFAULT_ACCENT = 0xFFFFC400;
    public static final int[] ACCENTS = {0xFFFFC400, 0xFF4ADE80, 0xFFFF6B6B};
    public static final String[] ACCENT_NAMES = {"Yellow", "Green", "Red"};

    /** Ink for text and glyphs on an accent fill: whichever of the two reads better on it. */
    public static final int INK_DARK = 0xFF141005;
    public static final int INK_LIGHT = 0xFFE2E2E2;

    public static Theme byId(String id) {
        for (Theme theme : ALL) {
            if (theme.id.equals(id)) {
                return theme;
            }
        }
        // Older builds stored the accent as the theme id. Those themes were all dark except "light".
        if ("light".equals(id)) {
            return LIGHT;
        }
        return DARK;
    }

    /** True when the stored id came from the old accent-carrying themes. */
    public static boolean isLegacyId(String id) {
        return "yellow".equals(id) || "blue".equals(id) || "green".equals(id);
    }

    /**
     * The accent he picked, nudged just far enough to stay visible on this theme.
     *
     * <p>A yellow that reads well on black disappears on a near-white background, so on the light
     * theme the accent is darkened until it clears 3:1 against the background; on the dark theme it
     * is lightened the same way. The hue is kept.
     */
    public static int accentFor(int accent, Theme theme) {
        int color = accent | 0xFF000000;
        for (int step = 0; step < 40 && contrast(color, theme.background) < 3.0; step++) {
            color = theme.light ? darken(color, 6) : lighten(color, 6);
        }
        return color;
    }

    public static int onColorFor(int accent) {
        return contrast(INK_DARK, accent) >= contrast(INK_LIGHT, accent) ? INK_DARK : INK_LIGHT;
    }

    /** The fill of an ordinary button and of the large D-pad circle. */
    public int buttonFill() {
        return surface;
    }

    /** The pressed fill: one clear step away from the resting fill, brighter on dark themes. */
    public int buttonPressed() {
        return light ? darken(surface, 12) : lighten(surface, 12);
    }

    /** The large D-pad circle uses the same fill as the buttons, so the screen reads as one set. */
    public int dpadFill() {
        return surface;
    }

    public static int lighten(int color, int amount) {
        int r = Math.min(255, ((color >> 16) & 0xFF) + amount);
        int g = Math.min(255, ((color >> 8) & 0xFF) + amount);
        int b = Math.min(255, (color & 0xFF) + amount);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    public static int darken(int color, int amount) {
        int r = Math.max(0, ((color >> 16) & 0xFF) - amount);
        int g = Math.max(0, ((color >> 8) & 0xFF) - amount);
        int b = Math.max(0, (color & 0xFF) - amount);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Relative luminance, used by the contrast test and by the volume label colour switch. */
    public static double luminance(int color) {
        double r = channel((color >> 16) & 0xFF);
        double g = channel((color >> 8) & 0xFF);
        double b = channel(color & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double channel(int value) {
        double c = value / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    public static double contrast(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        double lighter = Math.max(la, lb);
        double darker = Math.min(la, lb);
        return (lighter + 0.05) / (darker + 0.05);
    }
}
