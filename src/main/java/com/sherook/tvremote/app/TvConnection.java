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
            default:
                // CONNECTING carries its own detail: "Connecting...", or which retry is running.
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
                Session current = created;
                int attempt = 0;
                while (true) {
                    attempt++;
                    if (closed) {
                        if (current != null) {
                            current.close();
                        }
                        return;
                    }
                    try {
                        ProtocolLog.add("session connect " + host + " (attempt " + attempt + ")");
                        current.connect();
                        if (!closed) {
                            setState(State.READY, "Connected");
                        }
                        return;
                    } catch (Throwable t) {
                        if (current != null) {
                            current.close();
                        }
                        session = null;
                        ProtocolLog.add("attempt " + attempt + " failed: " + t);
                        if (closed) {
                            return;
                        }
                        if (attempt > MAX_ATTEMPTS) {
                            setState(State.FAILED, describe(t, host));
                            return;
                        }
                        // A set that is asleep, or whose remote service has just closed its port,
                        // answers nothing for a few seconds and then comes back. Waiting a little
                        // longer is worth more than telling the user the TV is gone.
                        setState(State.CONNECTING, retryText(t, attempt + 1, host));
                        if (!sleep(backoffMillis(attempt))) {
                            return;
                        }
                        if (closed) {
                            return;
                        }
                        current = factory.open(host);
                        if (current == null) {
                            if (!closed) {
                                setState(State.NONE, "Not connected");
                            }
                            return;
                        }
                        session = current;
                    }
                }
            }
        }, "tv-connection").start();
    }

    /** Waits between attempts. Returns false when the thread was interrupted. */
    private static boolean sleep(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private long backoffMillis(int attempt) {
        long[] table = backoff;
        int index = Math.min(attempt - 1, table.length - 1);
        return table[index];
    }

    /**
     * Replaces the waits between attempts, in milliseconds. The tests use this so they do not sleep
     * for the real backoff; nothing in the app calls it.
     */
    public void setRetryBackoffMillis(long... millis) {
        if (millis == null || millis.length == 0) {
            backoff = BACKOFF_MS;
            return;
        }
        backoff = millis.clone();
    }

    /**
     * How many attempts one connect call makes. The first try is immediate; the rest wait out a set
     * that is waking up or a service that has not reopened its port yet.
     */
    private static final int MAX_ATTEMPTS = 4;

    private static final long[] BACKOFF_MS = {1200L, 2500L, 4000L};

    private volatile long[] backoff = BACKOFF_MS;

    private static String retryText(Throwable cause, int nextAttempt, String host) {
        if (cause instanceof com.sherook.tvremote.net.TvErrors.NoTvServiceException) {
            return "The TV is not answering at " + host + " yet. Trying again ("
                    + nextAttempt + " of " + MAX_ATTEMPTS + ")...";
        }
        return "Connecting... (attempt " + nextAttempt + " of " + MAX_ATTEMPTS + ")";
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

    private static String describe(Throwable cause, String host) {
        if (cause instanceof com.sherook.tvremote.net.TvErrors.NoTvServiceException) {
            return "The TV is not answering at " + host + ". It may be asleep, or its address may "
                    + "have changed. Tap the name at the top to pick it again.";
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
