package com.sherook.tvremote.app;

/**
 * One colour per connection state, so the dot in the top bar can never be ambiguous.
 *
 * <p>Green means the handshake finished and keys will be sent, orange means the app is still trying
 * or the TV is not answering yet, red means the attempt failed, grey means nothing has been tried.
 */
public final class StatusColor {
    public static final int CONNECTED = 0xFF2FD35B;
    public static final int TRYING = 0xFFFFA726;
    public static final int FAILED = 0xFFEF5350;
    public static final int IDLE = 0xFF9A9A9A;

    private StatusColor() {
    }

    public static int forState(TvConnection.State state) {
        switch (state) {
            case READY:
                return CONNECTED;
            case WAKING:
            case CONNECTING:
                return TRYING;
            case FAILED:
                return FAILED;
            default:
                return IDLE;
        }
    }
}
