package com.sherook.tvremote.app;

import java.io.IOException;

/**
 * The one place that knows whether the phone can talk to the TV.
 *
 * <p>Both the status line and every button read this object: the state comes from {@link #state()}
 * and a press gets its answer from {@link #send(int)}, which is derived from that same state. There
 * is no second copy of "connected" anywhere in the UI.
 */
public final class TvConnection {
    public enum State {
        /** No session at all: nothing has been attempted, or it was closed. */
        NONE,
        /** A session exists but the TV has not finished the handshake. */
        CONNECTING,
        /** The handshake completed and keys can be sent. */
        READY,
        /** The attempt ended without a session: the TV is off, unreachable, or refused us. */
        FAILED
    }

    /** What happened to one key press. */
    public enum SendResult {
        SENT,
        CONNECTING,
        NOT_CONNECTED
    }

    /** The part of a session this class needs, so it can be tested without a socket. */
    public interface Session {
        void connect() throws IOException;

        void sendKey(int keyCode) throws IOException;

        void sendKey(int keyCode, int direction) throws IOException;

        /** Sends the whole text field to the TV. */
        void sendText(String text) throws IOException;

        /** True when the TV accepts text from the phone. */
        boolean imeAvailable();

        void close();
    }

    public interface Factory {
        Session open(String host);
    }

    /** Runs work on the thread that owns the views. Injected so this class stays Android-free. */
    public interface Dispatcher {
        void post(Runnable action);
    }

    public interface Listener {
        void onStateChanged(State state, String detail);

        void onVolume(int level, int max, boolean muted);

        /** The TV showed or dropped its text field. */
        void onTextField(boolean focused, String label);
    }

    private final Factory factory;
    private final Dispatcher dispatcher;
    private volatile Session session;
    private volatile State state = State.NONE;
    private volatile String detail = "Not connected";
    private volatile Listener listener;
    private volatile boolean closed;

    public TvConnection(Factory factory) {
        this(factory, new Dispatcher() {
            @Override
            public void post(Runnable action) {
                action.run();
            }
        });
    }

    public TvConnection(Factory factory, Dispatcher dispatcher) {
        this.factory = factory;
        this.dispatcher = dispatcher;
    }

    public void setListener(final Listener listener) {
        this.listener = listener;
        final Listener current = listener;
        if (current != null) {
            dispatcher.post(new Runnable() {
                @Override
                public void run() {
                    current.onStateChanged(state, detail);
                }
            });
        }
    }

    public State state() {
        return state;
    }

    /** The one string the status line shows. */
    public String statusText() {
        switch (state) {
            case READY:
                return "Connected";
            case CONNECTING:
                return "Connecting...";
            case FAILED:
                return detail;
            default:
                return detail;
        }
    }

    public void connect(final String host) {
        closed = false;
        // The session object is created here, on the calling thread, so the state and the command
        // path never disagree about whether a session exists.
        final Session created = factory.open(host);
        session = created;
        if (created == null) {
            setState(State.NONE, "Not connected");
            return;
        }
        setState(State.CONNECTING, "Connecting...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (closed) {
                    created.close();
                    return;
                }
                try {
                    ProtocolLog.add("session connect " + host);
                    created.connect();
                    if (!closed) {
                        setState(State.READY, "Connected");
                    }
                    return;
                } catch (IOException first) {
                    ProtocolLog.add("session failed: " + first + " - retrying once");
                } catch (Throwable t) {
                    ProtocolLog.add("session crashed: " + t);
                    created.close();
                    if (!closed) {
                        setState(State.FAILED, "Could not connect: " + t);
                    }
                    return;
                }
                // A stale session left on the TV side is common after an aborted connection, and our
                // own half-open TLS state is no good either. Throw the failed session away, open a
                // fresh one and give it one more try before telling the user anything.
                created.close();
                if (closed) {
                    return;
                }
                session = null;
                try {
                    Thread.sleep(900);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
                if (closed) {
                    return;
                }
                final Session fresh = factory.open(host);
                if (fresh == null) {
                    if (!closed) {
                        setState(State.NONE, "Not connected");
                    }
                    return;
                }
                session = fresh;
                try {
                    fresh.connect();
                    if (!closed) {
                        setState(State.READY, "Connected");
                    }
                } catch (IOException second) {
                    ProtocolLog.add("retry failed: " + second);
                    fresh.close();
                    session = null;
                    if (!closed) {
                        setState(State.FAILED, describe(second));
                    }
                } catch (Throwable t) {
                    ProtocolLog.add("retry crashed: " + t);
                    fresh.close();
                    session = null;
                    if (!closed) {
                        setState(State.FAILED, "Could not connect: " + t);
                    }
                }
            }
        }, "tv-connection").start();
    }

    /** Sends one key press, or says why it could not. */
    public SendResult send(int keyCode) {
        Session current = session;
        if (current == null) {
            return SendResult.NOT_CONNECTED;
        }
        if (state != State.READY) {
            return SendResult.CONNECTING;
        }
        try {
            current.sendKey(keyCode);
            return SendResult.SENT;
        } catch (IOException e) {
            ProtocolLog.add("send failed: " + e);
            setState(State.NONE, "The connection to the TV was lost");
            return SendResult.NOT_CONNECTED;
        }
    }

    /** Sends a key with an explicit direction; used by the diagnostics test. */
    public SendResult send(int keyCode, int direction) {
        Session current = session;
        if (current == null) {
            return SendResult.NOT_CONNECTED;
        }
        if (state != State.READY) {
            return SendResult.CONNECTING;
        }
        try {
            current.sendKey(keyCode, direction);
            return SendResult.SENT;
        } catch (IOException e) {
            ProtocolLog.add("send failed: " + e);
            return SendResult.NOT_CONNECTED;
        }
    }

    /** Called by the session adapter when the TV finishes the handshake. */
    public void markReady() {
        if (!closed) {
            setState(State.READY, "Connected");
        }
    }

    /** Called by the session adapter when the connection ends. */
    public void markLost(String reason) {
        if (closed) {
            return;
        }
        Session lost = session;
        session = null;
        setState(State.NONE, reason);
        if (lost != null) {
            lost.close();
        }
    }

    /** Sends typed text. Returns false when there is nothing to send it over. */
    public SendResult sendText(String text) {
        Session current = session;
        if (current == null || state != State.READY) {
            return state == State.READY ? SendResult.NOT_CONNECTED : SendResult.CONNECTING;
        }
        try {
            current.sendText(text);
            return SendResult.SENT;
        } catch (IOException e) {
            ProtocolLog.add("text failed: " + e);
            return SendResult.NOT_CONNECTED;
        }
    }

    /** True when the connected TV accepts text from the phone. */
    public boolean imeAvailable() {
        Session current = session;
        return current != null && current.imeAvailable();
    }

    /** Called by the session adapter when the TV shows or drops a text field. */
    public void onTextField(final boolean focused, final String label) {
        final Listener current = listener;
        if (current != null) {
            dispatcher.post(new Runnable() {
                @Override
                public void run() {
                    current.onTextField(focused, label);
                }
            });
        }
    }

    public void onVolume(final int level, final int max, final boolean muted) {
        final Listener current = listener;
        if (current != null) {
            dispatcher.post(new Runnable() {
                @Override
                public void run() {
                    current.onVolume(level, max, muted);
                }
            });
        }
    }

    public void disconnect() {
        closed = true;
        Session current = session;
        session = null;
        setState(State.NONE, "Not connected");
        if (current != null) {
            current.close();
        }
    }

    private void setState(final State newState, final String newDetail) {
        state = newState;
        detail = newDetail;
        final Listener current = listener;
        if (current != null) {
            // Never touch a view from the thread that runs the socket.
            dispatcher.post(new Runnable() {
                @Override
                public void run() {
                    current.onStateChanged(newState, newDetail);
                }
            });
        }
    }

    private static String describe(Throwable cause) {
        if (cause instanceof com.sherook.tvremote.net.TvErrors.NoTvServiceException) {
            return "The TV is not reachable. Check it is on and on the same Wi-Fi.";
        }
        if (cause instanceof com.sherook.tvremote.net.TvErrors.NotAndroidTvException) {
            return "The TV refused the session. On the TV, open Settings > Apps > See all apps > "
                    + "Show system apps > Android TV Remote Service > Storage > Clear data, then pair again.";
        }
        String message = cause.getMessage();
        if (message != null && message.contains("closed the connection during setup")) {
            return "The TV closed the session. On the TV, open Settings > Apps > See all apps > "
                    + "Show system apps > Android TV Remote Service > Storage > Clear data, then pair again.";
        }
        return message == null ? "Not connected" : message;
    }
}
