package com.sherook.tvremote.proto;

import java.io.IOException;

/**
 * Messages of the Android TV remote protocol (TV port 6466).
 *
 * <p>Field numbers come from remotemessage.proto as used by the Android TV Remote Service. Every
 * RemoteMessage carries exactly one payload field.
 */
public final class RemoteMessages {
    public static final int F_CONFIGURE = 1;
    public static final int F_SET_ACTIVE = 2;
    public static final int F_ERROR = 3;
    public static final int F_PING_REQUEST = 8;
    public static final int F_PING_RESPONSE = 9;
    public static final int F_KEY_INJECT = 10;
    public static final int F_IME_KEY_INJECT = 20;
    public static final int F_IME_BATCH_EDIT = 21;
    public static final int F_IME_SHOW_REQUEST = 22;
    public static final int F_START = 40;
    public static final int F_SET_VOLUME_LEVEL = 50;
    public static final int F_ADJUST_VOLUME_LEVEL = 51;
    public static final int F_APP_LINK_LAUNCH = 90;

    /** Feature bitmask negotiated in RemoteConfigure (remote.Feature). */
    public static final int FEATURE_PING = 1;
    public static final int FEATURE_KEY = 2;
    public static final int FEATURE_IME = 4;
    public static final int FEATURE_VOICE = 8;
    public static final int FEATURE_UNKNOWN_1 = 16;
    public static final int FEATURE_POWER = 32;
    public static final int FEATURE_VOLUME = 64;
    public static final int FEATURE_APP_LINK = 512;

    /** The features this client needs for the buttons it ships. */
    public static final int REQUIRED_FEATURES =
            FEATURE_PING | FEATURE_KEY | FEATURE_POWER | FEATURE_VOLUME | FEATURE_APP_LINK;

    /** Default ask, kept for tests: exactly the features we depend on. */
    public static final int CLIENT_FEATURES = REQUIRED_FEATURES;

    /** Names of the feature bits, so a log line says which one is which. */
    public static String featureName(int bit) {
        switch (bit) {
            case FEATURE_PING: return "PING";
            case FEATURE_KEY: return "KEY";
            case FEATURE_IME: return "IME";
            case FEATURE_VOICE: return "VOICE";
            case FEATURE_UNKNOWN_1: return "UNKNOWN_1";
            case FEATURE_POWER: return "POWER";
            case FEATURE_VOLUME: return "VOLUME";
            case 256: return "GAMEPAD";
            case FEATURE_APP_LINK: return "APP_LINK";
            case 2048: return "FIND_MY_REMOTE";
            default: return "bit" + bit;
        }
    }

    /** "PING|KEY|POWER" style rendering of a bitmask. */
    public static String describe(int mask) {
        StringBuilder builder = new StringBuilder();
        for (int bit = 0; bit < 32; bit++) {
            int value = 1 << bit;
            if ((mask & value) == 0) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('|');
            }
            builder.append(featureName(value));
        }
        return builder.length() == 0 ? "(none)" : builder.toString();
    }

    /**
     * What to ask the TV for.
     *
     * <p>The service rejects a request for a bit it did not offer, so the ask is always a subset of
     * what came in. Everything offered is requested: since 1.2.0 that includes the IME bridge, which
     * is the channel that carries typed text and the TV's "text field is open" prompts.
     */
    public static int negotiated(int offered) {
        return offered;
    }

    public static final String CLIENT_PACKAGE = "com.sherook.tvremote";
    /** Replaced at startup with the real package version, so the TV and the logs agree. */
    private static String clientAppVersion = "1.2.0";

    /** DeviceInfo as the real remote app fills it: model, manufacturer, os, os version. */
    private static volatile String clientModel = "Android";
    private static volatile String clientManufacturer = "Android";
    private static volatile String clientOsVersion = "1";

    /** Sets the version this build reports to the TV. Called once at startup. */
    public static void setClientAppVersion(String version) {
        if (version != null && version.length() > 0) {
            clientAppVersion = version;
        }
    }

    public static void setClientDevice(String model, String manufacturer, String osVersion) {
        clientModel = model == null ? "Android" : model;
        clientManufacturer = manufacturer == null ? "Android" : manufacturer;
        clientOsVersion = osVersion == null ? "1" : osVersion;
    }

    private RemoteMessages() {
    }

    public static byte[] configure(int features) {
        byte[] deviceInfo = Proto.build(out -> {
            Proto.writeString(out, 1, clientModel);
            Proto.writeString(out, 2, clientManufacturer);
            Proto.writeInt(out, 3, 1);              // 1 = Android, 2 = iOS
            Proto.writeString(out, 4, clientOsVersion);
            Proto.writeString(out, 5, CLIENT_PACKAGE);
            Proto.writeString(out, 6, clientAppVersion);
        });
        byte[] configure = Proto.build(out -> {
            Proto.writeInt(out, 1, features);
            Proto.writeMessage(out, 2, deviceInfo);
        });
        return Proto.build(out -> Proto.writeMessage(out, F_CONFIGURE, configure));
    }

    public static byte[] setActive(int features) {
        byte[] setActive = Proto.build(out -> Proto.writeInt(out, 1, features));
        return Proto.build(out -> Proto.writeMessage(out, F_SET_ACTIVE, setActive));
    }

    public static byte[] key(int keyCode, int direction) {
        byte[] inject = Proto.build(out -> {
            Proto.writeInt(out, 1, keyCode);
            Proto.writeInt(out, 2, direction);
        });
        return Proto.build(out -> Proto.writeMessage(out, F_KEY_INJECT, inject));
    }

    public static byte[] key(int keyCode) {
        return key(keyCode, KeyCodes.DIRECTION_SHORT);
    }

    public static byte[] pingResponse(int value) {
        byte[] response = Proto.build(out -> Proto.writeInt(out, 1, value));
        return Proto.build(out -> Proto.writeMessage(out, F_PING_RESPONSE, response));
    }

    /** Volume control values for ADJUST_VOLUME_LEVEL. */
    public static final int VOLUME_RAISE = 0;
    public static final int VOLUME_LOWER = 1;
    public static final int VOLUME_TOGGLE_MUTE = 2;

    /**
     * Asks the TV to change its volume. The device id has to be the one from the most recent
     * volume message; passing 0 is what the service treats as the default output on most sets.
     */
    public static byte[] adjustVolume(int audioDeviceId, int control) {
        byte[] adjust = Proto.build(out -> {
            Proto.writeInt(out, 1, audioDeviceId);
            Proto.writeInt(out, 2, control);
        });
        return Proto.build(out -> Proto.writeMessage(out, F_ADJUST_VOLUME_LEVEL, adjust));
    }

    /**
     * RemoteImeKeyInject: tells the TV that a phone keyboard is available for its text field.
     *
     * <p>Field numbers come from remotemessage.proto: app_info(1), text_field_status(2); the status
     * is counter_field(1), value(2), start(3), end(4), int5(5), label(6).
     */
    public static byte[] imeKeyInject(int counter, String value, int start, int end, String label) {
        return imeKeyInject(counter, 0, value, start, end, label);
    }

    /**
     * RemoteImeKeyInject with the TV's own counters echoed back.
     *
     * <p>Android TV's IME is counter based: the set sends RemoteImeBatchEdit with an ime_counter and
     * a field_counter, and it silently drops any injection whose counters do not match what it last
     * sent. Starting at zero and never reading the TV's message is why typing never appeared.
     */
    public static byte[] imeKeyInject(int counter, int fieldCounter, String value, int start,
            int end, String label) {
        byte[] status = Proto.build(out -> {
            Proto.writeInt(out, 1, counter);
            Proto.writeInt(out, 2, fieldCounter);
            Proto.writeString(out, 3, value == null ? "" : value);
            Proto.writeInt(out, 4, start);
            Proto.writeInt(out, 5, end);
            if (label != null && label.length() > 0) {
                Proto.writeString(out, 6, label);
            }
        });
        byte[] appInfo = Proto.build(out -> {
            Proto.writeInt(out, 1, counter);
            Proto.writeString(out, 10, "TV Remote");
            Proto.writeString(out, 12, CLIENT_PACKAGE);
        });
        byte[] inject = Proto.build(out -> {
            Proto.writeMessage(out, 1, appInfo);
            Proto.writeMessage(out, 2, status);
        });
        return Proto.build(out -> Proto.writeMessage(out, F_IME_KEY_INJECT, inject));
    }

    /**
     * RemoteImeBatchEdit: carries the whole text field to the TV.
     *
     * <p>ime_counter(1), field_counter(2), edit_info(3) repeated; each edit is insert(1) and
     * text_field_status(2) {start(1), end(2), value(3)}. The phone sends the full value with the
     * caret at the end, which is what the real remote app does for a mirror of the phone's field.
     */
    public static byte[] imeBatchEdit(int imeCounter, int fieldCounter, String value, int start,
            int end) {
        byte[] status = Proto.build(out -> {
            Proto.writeInt(out, 1, start);
            Proto.writeInt(out, 2, end);
            Proto.writeString(out, 3, value == null ? "" : value);
        });
        byte[] edit = Proto.build(out -> {
            Proto.writeInt(out, 1, 0);
            Proto.writeMessage(out, 2, status);
        });
        byte[] batch = Proto.build(out -> {
            Proto.writeInt(out, 1, imeCounter);
            Proto.writeInt(out, 2, fieldCounter);
            Proto.writeMessage(out, 3, edit);
        });
        return Proto.build(out -> Proto.writeMessage(out, F_IME_BATCH_EDIT, batch));
    }

    public static byte[] launchApp(String appLink) {
        byte[] launch = Proto.build(out -> Proto.writeString(out, 1, appLink));
        return Proto.build(out -> Proto.writeMessage(out, F_APP_LINK_LAUNCH, launch));
    }

    /** One decoded RemoteMessage from the TV. */
    public static final class Parsed {
        public int field;
        public int supportedFeatures;
        public String vendor;
        public String model;
        public String swVersion;
        public boolean started;
        public int pingValue;
        public int audioDeviceId;
        public int volumeLevel;
        public int volumeMax;
        public boolean volumeMuted;
        public boolean hasVolume;
        public int activeFeatures;
        public int keyCode;
        public int direction;
        public int errorCode;
        public String errorMessage;
        public boolean hasError;
        /** Text field state from a RemoteImeShowRequest. */
        public boolean hasTextField;
        /** IME counters from the TV's field 20/21 messages; a mismatched counter is dropped by the TV. */
        public int imeCounter;
        public int imeFieldCounter;
        public boolean hasImeCounters;
        public int textFieldCounter;
        public String textFieldValue;
        public String textFieldLabel;
    }

    public static Parsed parse(byte[] message) throws IOException {
        Parsed parsed = new Parsed();
        Cursor cursor = new Cursor(message);
        while (cursor.hasMore()) {
            int field = cursor.nextField();
            parsed.field = field;
            switch (field) {
                case F_CONFIGURE: {
                    Cursor configure = cursor.readMessage();
                    while (configure.hasMore()) {
                        int f = configure.nextField();
                        if (f == 1) {
                            parsed.supportedFeatures = configure.readInt();
                        } else if (f == 2) {
                            Cursor info = configure.readMessage();
                            while (info.hasMore()) {
                                int g = info.nextField();
                                if (g == 1) {
                                    parsed.model = info.readString();
                                } else if (g == 2) {
                                    parsed.vendor = info.readString();
                                } else if (g == 6) {
                                    parsed.swVersion = info.readString();
                                } else {
                                    info.skip();
                                }
                            }
                        } else {
                            configure.skip();
                        }
                    }
                    break;
                }
                case F_KEY_INJECT: {
                    Cursor inject = cursor.readMessage();
                    while (inject.hasMore()) {
                        int f = inject.nextField();
                        if (f == 1) {
                            parsed.keyCode = inject.readInt();
                        } else if (f == 2) {
                            parsed.direction = inject.readInt();
                        } else {
                            inject.skip();
                        }
                    }
                    break;
                }
                case F_IME_KEY_INJECT:
                case F_IME_BATCH_EDIT: {
                    Cursor ime = cursor.readMessage();
                    while (ime.hasMore()) {
                        int f = ime.nextField();
                        if (f == 1) {
                            parsed.imeCounter = ime.readInt();
                            parsed.hasImeCounters = true;
                        } else if (f == 2) {
                            // Either the field counter, or (in the key-inject form) a status message.
                            if (parsed.field == F_IME_KEY_INJECT) {
                                Cursor maybeStatus = ime.readMessage();
                                while (maybeStatus.hasMore()) {
                                    int g = maybeStatus.nextField();
                                    if (g == 1) {
                                        parsed.imeCounter = maybeStatus.readInt();
                                        parsed.hasImeCounters = true;
                                    } else if (g == 2) {
                                        parsed.imeFieldCounter = maybeStatus.readInt();
                                    } else if (g == 3) {
                                        parsed.textFieldValue = maybeStatus.readString();
                                    } else {
                                        maybeStatus.skip();
                                    }
                                }
                            } else {
                                parsed.imeFieldCounter = ime.readInt();
                                parsed.hasImeCounters = true;
                            }
                        } else if (f == 3) {
                            Cursor edit = ime.readMessage();
                            while (edit.hasMore()) {
                                int g = edit.nextField();
                                if (g == 2) {
                                    Cursor status = edit.readMessage();
                                    while (status.hasMore()) {
                                        int h = status.nextField();
                                        if (h == 3) {
                                            parsed.textFieldValue = status.readString();
                                        } else {
                                            status.skip();
                                        }
                                    }
                                } else {
                                    edit.skip();
                                }
                            }
                        } else {
                            ime.skip();
                        }
                    }
                    if (parsed.hasImeCounters) {
                        parsed.hasTextField = true;
                        parsed.textFieldCounter = parsed.imeFieldCounter;
                    }
                    break;
                }
                case F_START: {
                    Cursor start = cursor.readMessage();
                    while (start.hasMore()) {
                        int f = start.nextField();
                        if (f == 1) {
                            parsed.started = start.readBool();
                        } else {
                            start.skip();
                        }
                    }
                    break;
                }
                case F_SET_ACTIVE: {
                    Cursor active = cursor.readMessage();
                    while (active.hasMore()) {
                        int f = active.nextField();
                        if (f == 1) {
                            parsed.activeFeatures = active.readInt();
                        } else {
                            active.skip();
                        }
                    }
                    break;
                }
                case F_PING_REQUEST: {
                    Cursor ping = cursor.readMessage();
                    while (ping.hasMore()) {
                        int f = ping.nextField();
                        if (f == 1) {
                            parsed.pingValue = ping.readInt();
                        } else {
                            ping.skip();
                        }
                    }
                    break;
                }
                case F_PING_RESPONSE: {
                    Cursor pong = cursor.readMessage();
                    while (pong.hasMore()) {
                        int f = pong.nextField();
                        if (f == 1) {
                            parsed.pingValue = pong.readInt();
                        } else {
                            pong.skip();
                        }
                    }
                    break;
                }
                case F_SET_VOLUME_LEVEL: {
                    Cursor volume = cursor.readMessage();
                    parsed.hasVolume = true;
                    while (volume.hasMore()) {
                        int f = volume.nextField();
                        if (f == 1) {
                            parsed.audioDeviceId = volume.readInt();
                        } else if (f == 6) {
                            parsed.volumeMax = volume.readInt();
                        } else if (f == 7) {
                            parsed.volumeLevel = volume.readInt();
                        } else if (f == 8) {
                            parsed.volumeMuted = volume.readBool();
                        } else {
                            volume.skip();
                        }
                    }
                    break;
                }
                case F_IME_SHOW_REQUEST: {
                    Cursor show = cursor.readMessage();
                    parsed.hasTextField = true;
                    while (show.hasMore()) {
                        int f = show.nextField();
                        if (f == 2) {
                            Cursor status = show.readMessage();
                            while (status.hasMore()) {
                                int g = status.nextField();
                                if (g == 1) {
                                    parsed.textFieldCounter = status.readInt();
                                } else if (g == 2) {
                                    parsed.textFieldValue = status.readString();
                                } else if (g == 6) {
                                    parsed.textFieldLabel = status.readString();
                                } else {
                                    status.skip();
                                }
                            }
                        } else {
                            show.skip();
                        }
                    }
                    break;
                }
                case F_ERROR: {
                    Cursor error = cursor.readMessage();
                    parsed.hasError = true;
                    while (error.hasMore()) {
                        int f = error.nextField();
                        if (f == 1) {
                            parsed.errorCode = error.readInt();
                        } else if (f == 2) {
                            parsed.errorMessage = error.readString();
                        } else {
                            error.skip();
                        }
                    }
                    break;
                }
                default:
                    cursor.skip();
                    break;
            }
        }
        return parsed;
    }
}
