package com.sherook.tvremote.proto;

/** Android key codes used by the remote, with the protocol enum values. */
public final class KeyCodes {
    public static final int UNKNOWN = 0;
    public static final int HOME = 3;
    public static final int BACK = 4;
    public static final int DPAD_UP = 19;
    public static final int DPAD_DOWN = 20;
    public static final int DPAD_LEFT = 21;
    public static final int DPAD_RIGHT = 22;
    public static final int DPAD_CENTER = 23;
    /** KEYCODE_ENTER: commits a text field on the TV. */
    public static final int ENTER = 66;
    public static final int VOLUME_UP = 24;
    public static final int VOLUME_DOWN = 25;
    public static final int POWER = 26;
    public static final int MENU = 82;
    public static final int MEDIA_PLAY_PAUSE = 85;
    public static final int MEDIA_STOP = 86;
    public static final int MEDIA_NEXT = 87;
    public static final int MEDIA_PREVIOUS = 88;
    public static final int MEDIA_REWIND = 89;
    public static final int MEDIA_FAST_FORWARD = 90;
    public static final int MUTE = 164;
    public static final int INFO = 165;
    public static final int CHANNEL_UP = 166;
    public static final int CHANNEL_DOWN = 167;
    public static final int TV_INPUT = 178;
    public static final int MEDIA_PLAY = 126;
    public static final int MEDIA_PAUSE = 127;
    public static final int SETTINGS = 176;

    /** RemoteDirection enum values from remotemessage.proto. */
    public static final int DIRECTION_UNKNOWN = 0;
    public static final int DIRECTION_START_LONG = 1;
    public static final int DIRECTION_END_LONG = 2;
    public static final int DIRECTION_SHORT = 3;

    private KeyCodes() {
    }

    /** Human readable name for logs and tests. */
    public static String name(int keyCode) {
        switch (keyCode) {
            case HOME: return "HOME";
            case BACK: return "BACK";
            case DPAD_UP: return "DPAD_UP";
            case DPAD_DOWN: return "DPAD_DOWN";
            case DPAD_LEFT: return "DPAD_LEFT";
            case DPAD_RIGHT: return "DPAD_RIGHT";
            case DPAD_CENTER: return "DPAD_CENTER";
            case ENTER: return "ENTER";
            case VOLUME_UP: return "VOLUME_UP";
            case VOLUME_DOWN: return "VOLUME_DOWN";
            case POWER: return "POWER";
            case MENU: return "MENU";
            case MUTE: return "MUTE";
            case CHANNEL_UP: return "CHANNEL_UP";
            case CHANNEL_DOWN: return "CHANNEL_DOWN";
            case INFO: return "INFO";
            case TV_INPUT: return "TV_INPUT";
            case MEDIA_PLAY_PAUSE: return "MEDIA_PLAY_PAUSE";
            case MEDIA_NEXT: return "MEDIA_NEXT";
            case MEDIA_PREVIOUS: return "MEDIA_PREVIOUS";
            case MEDIA_REWIND: return "MEDIA_REWIND";
            case MEDIA_FAST_FORWARD: return "MEDIA_FAST_FORWARD";
            default: return "KEYCODE_" + keyCode;
        }
    }
}
