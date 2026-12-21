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

        /** Sends one typed piece to the TV's field, as the character is typed. */
        void typeText(String text) throws IOException;

        /** True when the TV accepts text from the phone. */
        boolean imeAvailable();

        /** One POWER key on this session, before the TV reports started=true. Wake path only. */
        void requestPowerOnBoot();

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
        void onTextField(boolean focused, String label, String value, boolean showRequest);
    }

    private final Factory factory;
    private final Dispatcher dispatcher;
    private volatile Session session;
    private volatile State state = State.NONE;
    /** Set only when the TV reported started=false: positive evidence the set is not running. */
    private volatile boolean tvReportedBooting;
    private volatile String detail = "Not connected";
    private volatile Listener listener;
    private volatile boolean closed;
    private volatile boolean paused;
    /** True while a connect loop is running, so a second request cannot start another one. */
    private volatile boolean loopRunning;
    /** Set when the TV said it is going off: automatic connects stay away until the user asks. */
    private volatile boolean retrySuppressed;
    private volatile String lastHost;
    /** Bumped by every connect, pause and power-off stop, so only the newest loop acts. */
    private volatile int generation;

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

    /**
     * Asks for a connection from anywhere that is not the user picking a device.
     *
     * <p>One supervisor per app: if a loop is already running for this address it is left alone, so
     * a wake retry, a discovery refresh and a resume cannot each start their own loop with its own
     * attempt counter. That is what kept a switched-off TV under a connect every few seconds.
     */
    public void requestConnect(final String host) {
        synchronized (this) {
            if (retrySuppressed) {
                return;
            }
            if (state == State.READY) {
                // The session is up. Asking for another one would close the one that works.
                return;
            }
            if (loopRunning && host != null && host.equals(lastHost)) {
                return;
            }
        }
        connect(host);
    }

    /** True while a connect loop owns the connection. */
    public boolean isWorking() {
        return loopRunning;
    }

    /** The user asked for this connection: it clears a power-off stop and replaces the loop. */
    public void connect(final String host) {
        // One loop at a time, and one session at a time. A powered-off TV used to be hammered with a
        // new TLS connection every one to four seconds because two loops ran side by side.
        final int mine;
        Session previous;
        synchronized (this) {
            mine = ++generation;
            closed = false;
            paused = false;
            retrySuppressed = false;
            loopRunning = true;
            lastHost = host;
            previous = session;
            session = null;
        }
        if (previous != null) {
            // Close the old session before opening a new one.
            previous.close();
        }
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
                runAttempts(mine, host, created);
            }
        }, "tv-connection").start();
    }

    /** The attempts for one connect call, on its own thread. */
    private void runAttempts(int mine, String host, Session first) {
        Session current = first;
        int attempt = 0;
        while (true) {
            attempt++;
            if (!current(mine) || closed) {
                if (current != null) {
                    current.close();
                }
                finishLoop(mine);
                return;
            }
            try {
                ProtocolLog.add("session connect " + host + " (attempt " + attempt + ")");
                current.connect();
                if (current(mine) && !closed) {
                    setState(State.READY, "Connected");
                }
                finishLoop(mine);
                return;
            } catch (Throwable t) {
                if (current != null) {
                    current.close();
                }
                session = null;
                ProtocolLog.add("attempt " + attempt + " failed: " + t);
                if (!current(mine) || closed) {
                    finishLoop(mine);
                    return;
                }
                if (t instanceof com.sherook.tvremote.net.TvErrors.TvBootTimeoutException) {
                    // The set answered, said it was booting and never finished. Repeating the
                    // three-minute wait would only make the phone lie to the person holding it.
                    setState(State.FAILED, describe(t, host));
                    finishLoop(mine);
                    return;
                }
                if (attempt > backoff.length) {
                    setState(State.FAILED, describe(t, host));
                    finishLoop(mine);
                    return;
                }
                // A set that is off, or whose remote service has just closed its port, answers
                // nothing for a while. Wait longer each time instead of hammering it, and say what
                // is happening rather than repeating "not reachable".
                setState(State.CONNECTING, retryText(t, attempt + 1, host));
                if (!sleep(backoffMillis(attempt))) {
                    finishLoop(mine);
                    return;
                }
                if (!current(mine) || closed) {
                    finishLoop(mine);
                    return;
                }
                current = factory.open(host);
                if (current == null) {
                    if (current(mine)) {
                        setState(State.NONE, "Not connected");
                    }
                    finishLoop(mine);
                    return;
                }
                session = current;
            }
        }
    }

    /** True while this loop still owns the connection. */
    private boolean current(int mine) {
        return mine == generation && !paused;
    }

    private void finishLoop(int mine) {
        if (mine == generation) {
            loopRunning = false;
        }
    }

    /**
     * Stops retrying for now, keeping the last address.
     *
     * <p>Called when the screen goes to the background: a phone in a pocket must not keep opening
     * connections to a TV that is off.
     */
    public void pause() {
        synchronized (this) {
            paused = true;
            generation++;
            loopRunning = false;
        }
        Session current = session;
        session = null;
        if (current != null) {
            current.close();
        }
        setState(State.NONE, "Paused while the app is in the background");
    }

    /**
     * Asks the session for one POWER key before the TV reports started=true.
     *
     * <p>Called only from the wake path, so a reconnect the app started by itself never presses a
     * key on a TV nobody asked to wake.
     */
    public void requestPowerOnBoot() {
        Session current = session;
        if (current != null) {
            current.requestPowerOnBoot();
        }
    }

    /**
     * The TV said it is booting. Nothing is torn down: the session is held and this is what the
     * status line says while it waits.
     */
    public void noteBooting() {
        if (state == State.READY) {
            return;
        }
        tvReportedBooting = true;
        setState(State.CONNECTING, "The TV is starting up...");
    }

    /**
     * True only when the TV itself said it is not started.
     *
     * <p>This is the only evidence the app has that the set is off. A CONNECTING state, a failed
     * attempt or a silent socket is not evidence: a TV that is on but slow to answer looks exactly
     * the same, and sending it a POWER key would switch it off.
     */
    public boolean evidenceTvIsOff() {
        return tvReportedBooting;
    }

    /** Picks the connection back up, if the app had one. */
    public void resume() {
        String host = lastHost;
        if (host == null || retrySuppressed) {
            return;
        }
        if (state == State.READY || state == State.CONNECTING || loopRunning) {
            return;
        }
        requestConnect(host);
    }

    /**
     * Stops every retry because the TV said it is going off.
     *
     * <p>Retrying a set that has just been switched off is pointless and rude to the network; the
     * power button offers the wake path instead.
     */
    public void stopForPowerOff(String message) {
        synchronized (this) {
            generation++;
            loopRunning = false;
            retrySuppressed = true;
        }
        Session current = session;
        session = null;
        if (current != null) {
            current.close();
        }
        setState(State.NONE, message == null || message.length() == 0
                ? "The TV is off" : message);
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
     * The waits between attempts: one second, doubling to a thirty-second cap.
     *
     * <p>Seven attempts span about a minute, which is long enough for a TV that is waking up and
     * short enough that a set that is simply off is left alone.
     */
    private static final long[] BACKOFF_MS = {1000L, 2000L, 4000L, 8000L, 15000L, 30000L};

    private volatile long[] backoff = BACKOFF_MS;

    private static String retryText(Throwable cause, int nextAttempt, String host) {
        if (cause instanceof com.sherook.tvremote.net.TvErrors.NoTvServiceException) {
            return "The TV is not answering at " + host + ". Trying again in "
                    + (nextAttempt == 2 ? "a second" : "a little longer") + "...";
        }
        return "Connecting... (attempt " + nextAttempt + ")";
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
    public void markReady(Session source) {
        if (closed) {
            return;
        }
        synchronized (this) {
            if (source != null && source != session) {
                // A replaced session finishing late must not make the new one look ready.
                return;
            }
            // The set is up: whatever it said while booting no longer describes it.
            tvReportedBooting = false;
        }
        setState(State.READY, "Connected");
    }

    /** Called by the session adapter when the connection ends. */
    public void markLost(Session source, String reason) {
        if (closed) {
            return;
        }
        synchronized (this) {
            if (source != null && source != session) {
                // A stale session's goodbye. The live session is somebody else's business.
                return;
            }
        }
        Session lost = session;
        session = null;
        setState(State.NONE, reason);
        if (lost != null) {
            lost.close();
        }
    }

    /** Sends one typed piece to the TV's text field, as it is typed. */
    public SendResult typeText(String text) {
        Session current = session;
        if (current == null) {
            return SendResult.NOT_CONNECTED;
        }
        if (state != State.READY) {
            return SendResult.CONNECTING;
        }
        try {
            current.typeText(text);
            return SendResult.SENT;
        } catch (IOException e) {
            ProtocolLog.add("type failed: " + e);
            return SendResult.NOT_CONNECTED;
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
    public void onTextField(final boolean focused, final String label, final String value,
            final boolean showRequest) {
        final Listener current = listener;
        if (current != null) {
            dispatcher.post(new Runnable() {
                @Override
                public void run() {
                    current.onTextField(focused, label, value, showRequest);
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
        if (cause instanceof com.sherook.tvremote.net.TvErrors.NotThePairedTvException) {
            return "The TV at this address is not the one this phone paired with. If you changed "
                    + "the TV, forget it and pair again.";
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
        return plainSentence(cause);
    }

    /**
     * A sentence for the status line, never the exception's own text.
     *
     * <p>The raw message is for the log. "java.net.SocketException: Socket closed" on the screen
     * tells the person holding the phone nothing.
     */
    /** The plain sentence for a failure, for callers that only hold a throwable. */
    public static String plainFor(Throwable cause) {
        return plainSentence(cause);
    }

    private static String plainSentence(Throwable cause) {
        if (cause == null) {
            return "Disconnected";
        }
        if (cause instanceof com.sherook.tvremote.net.TvErrors.NotThePairedTvException) {
            return "The TV at this address is not the one this phone paired with. If you changed "
                    + "the TV, forget it and pair again.";
        }
        if (cause instanceof com.sherook.tvremote.net.TvErrors.TvBootTimeoutException) {
            return "The TV did not finish starting up, so it was not woken.";
        }
        if (cause instanceof java.net.SocketTimeoutException) {
            return "The TV did not answer in time.";
        }
        if (cause instanceof java.net.ConnectException) {
            return "The TV is not answering.";
        }
        if (cause instanceof java.net.UnknownHostException) {
            return "The TV's address could not be found.";
        }
        if (cause instanceof java.net.SocketException) {
            return "The connection was closed.";
        }
        if (cause instanceof java.io.EOFException) {
            return "The TV closed the connection.";
        }
        if (cause instanceof javax.net.ssl.SSLException) {
            return "The TV's secure connection failed.";
        }
        if (cause instanceof IOException) {
            return "The connection to the TV failed.";
        }
        return "The connection to the TV failed.";
    }
}
