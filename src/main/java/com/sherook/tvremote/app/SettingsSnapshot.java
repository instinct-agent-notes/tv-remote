package com.sherook.tvremote.app;

import java.util.HashMap;
import java.util.Map;

/**
 * The appearance settings as plain values, so they can be persisted and tested without Android.
 *
 * <p>Every read clamps to something usable: an unknown theme falls back to the default, a column
 * count outside 3..6 is pulled back into range.
 */
public final class SettingsSnapshot {
    public final String themeId;
    public final int accent;
    public final String font;
    public final String buttonSize;
    public final int columns;
    public final boolean mediaRow;
    public final boolean pageDots;
    public final boolean channelPill;
    public final boolean volumePill;
    public final boolean typeOnTv;
    public final boolean keyboardAuto;
    public final boolean voiceAuto;
    public final boolean wakeOnLan;
    public final boolean wakeOnLaunch;

    public static final int DEFAULT_ACCENT = com.sherook.tvremote.ui.Theme.DEFAULT_ACCENT;
    public static final String SIZE_SMALL = "small";
    public static final String SIZE_MEDIUM = "medium";
    public static final String SIZE_LARGE = "large";

    public SettingsSnapshot(String themeId, int accent, String font, int columns, boolean mediaRow,
            boolean pageDots, boolean channelPill, boolean volumePill) {
        this(themeId, accent, font, columns, SIZE_MEDIUM, mediaRow, pageDots, channelPill,
                volumePill);
    }

    public SettingsSnapshot(String themeId, int accent, String font, int columns, String buttonSize,
            boolean mediaRow, boolean pageDots, boolean channelPill, boolean volumePill) {
        this(themeId, accent, font, columns, buttonSize, mediaRow, pageDots, channelPill, volumePill,
                true, true, false, true, false);
    }

    public SettingsSnapshot(String themeId, int accent, String font, int columns, String buttonSize,
            boolean mediaRow, boolean pageDots, boolean channelPill, boolean volumePill,
            boolean typeOnTv, boolean keyboardAuto, boolean voiceAuto, boolean wakeOnLan,
            boolean wakeOnLaunch) {
        this.themeId = themeId == null || themeId.length() == 0 ? "dark" : themeId;
        this.accent = accent | 0xFF000000;
        this.font = font == null || font.length() == 0 ? "Inter" : font;
        this.buttonSize = SIZE_SMALL.equals(buttonSize) || SIZE_LARGE.equals(buttonSize)
                ? buttonSize : SIZE_MEDIUM;
        this.columns = Math.max(3, Math.min(6, columns));
        this.mediaRow = mediaRow;
        this.pageDots = pageDots;
        this.channelPill = channelPill;
        this.volumePill = volumePill;
        this.typeOnTv = typeOnTv;
        this.keyboardAuto = keyboardAuto;
        this.voiceAuto = voiceAuto;
        this.wakeOnLan = wakeOnLan;
        this.wakeOnLaunch = wakeOnLaunch;
    }

    public static SettingsSnapshot defaults() {
        return new SettingsSnapshot("dark", DEFAULT_ACCENT, "Inter", 3, true, true, true, true);
    }

    public Map<String, String> toMap() {
        Map<String, String> map = new HashMap<String, String>();
        map.put("appearance_theme", themeId);
        map.put("accent_color", String.valueOf(accent));
        map.put("appearance_font", font);
        map.put("appearance_columns", String.valueOf(columns));
        map.put("button_size", buttonSize);
        map.put("show_media_row", String.valueOf(mediaRow));
        map.put("show_page_dots", String.valueOf(pageDots));
        map.put("show_channel_pill", String.valueOf(channelPill));
        map.put("show_volume_pill", String.valueOf(volumePill));
        map.put("type_on_tv", String.valueOf(typeOnTv));
        map.put("keyboard_auto", String.valueOf(keyboardAuto));
        map.put("voice_auto", String.valueOf(voiceAuto));
        map.put("wake_on_lan", String.valueOf(wakeOnLan));
        map.put("wake_on_launch", String.valueOf(wakeOnLaunch));
        return map;
    }

    public static SettingsSnapshot fromMap(Map<String, String> map) {
        SettingsSnapshot defaults = defaults();
        if (map == null) {
            return defaults;
        }
        int columns = defaults.columns;
        try {
            columns = Integer.parseInt(map.get("appearance_columns"));
        } catch (RuntimeException ignored) {
            // keep the default
        }
        int accent = defaults.accent;
        try {
            accent = Integer.parseInt(map.get("accent_color"));
        } catch (RuntimeException ignored) {
            // no stored accent: fall back, then let the legacy theme id decide below
        }
        String theme = map.get("appearance_theme");
        if (map.get("accent_color") == null && theme != null) {
            // Older builds stored the accent inside the theme name.
            if ("blue".equals(theme)) {
                accent = 0xFF3DA5FF;
            } else if ("green".equals(theme)) {
                accent = 0xFF4ADE80;
            } else if ("yellow".equals(theme) || "light".equals(theme)) {
                accent = 0xFFFFC400;
            }
        }
        return new SettingsSnapshot(
                theme,
                accent,
                map.get("appearance_font"),
                columns,
                map.get("button_size"),
                bool(map.get("show_media_row"), true),
                bool(map.get("show_page_dots"), true),
                bool(map.get("show_channel_pill"), true),
                bool(map.get("show_volume_pill"), true),
                bool(map.get("type_on_tv"), true),
                bool(map.get("keyboard_auto"), true),
                bool(map.get("voice_auto"), false),
                bool(map.get("wake_on_lan"), true),
                bool(map.get("wake_on_launch"), false));
    }

    private static boolean bool(String value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        return "true".equalsIgnoreCase(value);
    }

    public SettingsSnapshot with(String themeId, String font, int columns) {
        return new SettingsSnapshot(themeId, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill);
    }

    public SettingsSnapshot withSize(String size) {
        return new SettingsSnapshot(themeId, accent, font, columns, size, mediaRow, pageDots,
                channelPill, volumePill);
    }

    public SettingsSnapshot withAccent(int newAccent) {
        return new SettingsSnapshot(themeId, newAccent, font, columns, buttonSize, mediaRow,
                pageDots, channelPill, volumePill);
    }

    public SettingsSnapshot withVisibility(boolean mediaRow, boolean pageDots,
            boolean channelPill, boolean volumePill) {
        return new SettingsSnapshot(themeId, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill, typeOnTv, keyboardAuto, voiceAuto, wakeOnLan, wakeOnLaunch);
    }

    public SettingsSnapshot withTypeOnTv(boolean value) {
        return new SettingsSnapshot(themeId, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill, value, keyboardAuto, voiceAuto, wakeOnLan, wakeOnLaunch);
    }

    public SettingsSnapshot withKeyboardAuto(boolean value) {
        return new SettingsSnapshot(themeId, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill, typeOnTv, value, voiceAuto, wakeOnLan, wakeOnLaunch);
    }

    public SettingsSnapshot withVoiceAuto(boolean value) {
        return new SettingsSnapshot(themeId, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill, typeOnTv, keyboardAuto, value, wakeOnLan, wakeOnLaunch);
    }

    public SettingsSnapshot withWakeOnLan(boolean value) {
        return new SettingsSnapshot(themeId, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill, typeOnTv, keyboardAuto, voiceAuto, value, wakeOnLaunch);
    }

    public SettingsSnapshot withWakeOnLaunch(boolean value) {
        return new SettingsSnapshot(themeId, accent, font, columns, buttonSize, mediaRow, pageDots,
                channelPill, volumePill, typeOnTv, keyboardAuto, voiceAuto, wakeOnLan, value);
    }
}
