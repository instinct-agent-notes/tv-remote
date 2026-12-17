package com.sherook.tvremote.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.sherook.tvremote.ui.Theme;

/**
 * The user's appearance choices: surface theme, accent colour, font, button size, columns and which
 * parts of the remote are shown.
 *
 * <p>Kept in the same preferences file as the paired TVs, so it survives updates. Everything goes
 * through {@link SettingsSnapshot}, so what is saved and what the screen is built from cannot drift
 * apart.
 */
public final class Appearance {
    private static final String KEY_POINTER_SENSITIVITY = "pointer_sensitivity";
    private static final String PREFS = "tvremote";
    private static final String KEY_THEME = "appearance_theme";
    private static final String KEY_FONT = "appearance_font";
    private static final String KEY_COLUMNS = "appearance_columns";
    private static final String KEY_ACCENT = "accent_color";
    private static final String KEY_SIZE = "button_size";

    public static final String[] FONTS =
            {"Inter", "Poppins", "Rubik", "Space Grotesk", "Cairo", "IBM Plex Sans Arabic"};
    public static final String[] FONT_FILES = {
            "fonts/Inter.ttf",
            "fonts/Poppins-Regular.ttf",
            "fonts/Rubik.ttf",
            "fonts/SpaceGrotesk.ttf",
            "fonts/cairo.ttf",
            "fonts/IBMPlexSansArabic-Regular.ttf"};
    public static final int[] COLUMN_CHOICES = {3, 4, 5, 6};

    private static Theme theme = Theme.DARK;
    private static int accent = Theme.DEFAULT_ACCENT;
    private static String font = FONTS[0];
    private static int columns = 3;
    private static String buttonSize = SettingsSnapshot.SIZE_MEDIUM;
    private static boolean mediaRow = true;
    private static boolean pageDots = true;
    private static boolean channelPill = true;
    private static boolean volumePill = true;
    private static boolean typeOnTv = true;
    private static boolean keyboardAuto = true;
    private static boolean voiceAuto = false;
    private static boolean wakeOnLan = true;
    private static boolean wakeOnLaunch = false;
    private static float pointerSensitivity = PointerSpeed.DEFAULT;
    private static int revision;

    private Appearance() {
    }

    public static void load(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        java.util.Map<String, String> map = new java.util.HashMap<String, String>();
        map.put("appearance_theme", prefs.getString(KEY_THEME, null));
        map.put("appearance_font", prefs.getString(KEY_FONT, null));
        map.put("appearance_columns", String.valueOf(prefs.getInt(KEY_COLUMNS, 3)));
        if (prefs.contains(KEY_ACCENT)) {
            map.put("accent_color",
                    String.valueOf(prefs.getInt(KEY_ACCENT, SettingsSnapshot.DEFAULT_ACCENT)));
        }
        map.put("button_size", prefs.getString(KEY_SIZE, null));
        map.put("show_media_row", String.valueOf(prefs.getBoolean("show_media_row", true)));
        map.put("show_page_dots", String.valueOf(prefs.getBoolean("show_page_dots", true)));
        map.put("show_channel_pill", String.valueOf(prefs.getBoolean("show_channel_pill", true)));
        map.put("show_volume_pill", String.valueOf(prefs.getBoolean("show_volume_pill", true)));
        map.put("type_on_tv", String.valueOf(prefs.getBoolean("type_on_tv", true)));
        map.put("keyboard_auto", String.valueOf(prefs.getBoolean("keyboard_auto", true)));
        map.put("voice_auto", String.valueOf(prefs.getBoolean("voice_auto", false)));
        pointerSensitivity = Math.max(PointerSpeed.MIN, Math.min(PointerSpeed.MAX,
                prefs.getFloat(KEY_POINTER_SENSITIVITY, PointerSpeed.DEFAULT)));
        map.put("wake_on_lan", String.valueOf(prefs.getBoolean("wake_on_lan", true)));
        map.put("wake_on_launch", String.valueOf(prefs.getBoolean("wake_on_launch", false)));
        apply(SettingsSnapshot.fromMap(map));
    }

    /** The current settings as a plain snapshot, for the tests and for saving. */
    public static SettingsSnapshot snapshot() {
        return new SettingsSnapshot(theme.id, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill, typeOnTv, keyboardAuto, voiceAuto, wakeOnLan, wakeOnLaunch);
    }

    public static void save(Context context, SettingsSnapshot snapshot) {
        apply(snapshot);
        revision++;
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME, theme.id)
                .putString(KEY_FONT, font)
                .putInt(KEY_COLUMNS, columns)
                .putInt(KEY_ACCENT, accent)
                .putString(KEY_SIZE, buttonSize)
                .putBoolean("show_media_row", mediaRow)
                .putBoolean("show_page_dots", pageDots)
                .putBoolean("show_channel_pill", channelPill)
                .putBoolean("show_volume_pill", volumePill)
                .putBoolean("type_on_tv", typeOnTv)
                .putBoolean("keyboard_auto", keyboardAuto)
                .putBoolean("voice_auto", voiceAuto)
                .putBoolean("wake_on_lan", wakeOnLan)
                .putBoolean("wake_on_launch", wakeOnLaunch)
                .apply();
    }

    private static void apply(SettingsSnapshot snapshot) {
        theme = Theme.byId(snapshot.themeId);
        accent = snapshot.accent;
        font = snapshot.font;
        columns = snapshot.columns;
        buttonSize = snapshot.buttonSize;
        mediaRow = snapshot.mediaRow;
        pageDots = snapshot.pageDots;
        channelPill = snapshot.channelPill;
        volumePill = snapshot.volumePill;
        typeOnTv = snapshot.typeOnTv;
        keyboardAuto = snapshot.keyboardAuto;
        voiceAuto = snapshot.voiceAuto;
        wakeOnLan = snapshot.wakeOnLan;
        wakeOnLaunch = snapshot.wakeOnLaunch;
    }

    public static boolean showMediaRow() {
        return mediaRow;
    }

    public static boolean showPageDots() {
        return pageDots;
    }

    public static boolean showChannelPill() {
        return channelPill;
    }

    public static boolean showVolumePill() {
        return volumePill;
    }

    public static boolean typeOnTv() {
        return typeOnTv;
    }

    public static boolean keyboardOpensAutomatically() {
        return keyboardAuto;
    }

    public static boolean voiceSendsAutomatically() {
        return voiceAuto;
    }

    public static boolean wakeOnLan() {
        return wakeOnLan;
    }

    /** How much a finger drag is multiplied before it becomes D-pad steps. */
    public static float pointerSensitivity() {
        return pointerSensitivity;
    }

    public static void setPointerSensitivity(android.content.Context context, float value) {
        pointerSensitivity = Math.max(PointerSpeed.MIN, Math.min(PointerSpeed.MAX, value));
        revision++;
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putFloat(KEY_POINTER_SENSITIVITY, pointerSensitivity).apply();
    }

    public static boolean wakeOnLaunch() {
        return wakeOnLaunch;
    }

    public static Theme theme() {
        return theme;
    }

    /** The accent colour in use, everywhere the accent appears. */
    public static int accent() {
        return accent;
    }

    public static String font() {
        return font;
    }

    public static int columns() {
        return columns;
    }

    public static String buttonSize() {
        return buttonSize;
    }

    public static int revision() {
        return revision;
    }

    /** The asset path for the chosen font, or null for the system font. */
    public static String fontAsset() {
        for (int i = 0; i < FONTS.length; i++) {
            if (FONTS[i].equals(font)) {
                return FONT_FILES[i];
            }
        }
        return null;
    }
}
