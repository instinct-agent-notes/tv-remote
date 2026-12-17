package com.sherook.tvremote.app;

import com.sherook.tvremote.net.DeviceProbe;
import com.sherook.tvremote.net.PairingSession;
import com.sherook.tvremote.net.ServerCertInfo;
import com.sherook.tvremote.net.TvErrors;

/**
 * Drives "find the TV, start pairing, take the code" as one state machine that outlives the screen.
 *
 * <p>This exists because of a real crash: the TV showed its six-character code, the screen went away
 * while the socket was still open, and the teardown of that socket threw on the UI thread and took
 * the whole app down. Two rules follow from it and both live here:
 *
 * <ul>
 *   <li>Nothing in this class ever asks a screen to close. A failed probe, a silent address or a
 *       retry only changes the stage and the message.</li>
 *   <li>The pairing session lives in this object, not in an activity, so a re-created screen finds
 *       the same session still open and shows the code entry again.</li>
 * </ul>
 *
 * <p>All socket work runs on this class's own thread; every callback is posted through the injected
 * dispatcher so a screen is only ever touched from the thread that owns it.
 */
public final class PairingFlow {
    public enum Stage {
        /** Nothing is running. */
        IDLE,
        /** Probing the address, retrying while the set is silent. */
        CHECKING,
        /** The pairing handshake is running; the TV is showing its code. */
        PAIRING,
        /** A live pairing session is waiting for the six characters. */
        CODE,
        /** Pairing finished; the TV is paired. */
        PAIRED,
        /** The attempt ended with a message for the user. */
        FAILED
    }

    /** Looks at one address. Injected so the flow can be driven without a network. */
    public interface Prober {
        DeviceProbe.Result probe(String host, int timeoutMillis);
    }

    /** Opens a pairing session. Injected so the flow can be driven without a socket. */
    public interface Sessions {
        PairingSession open(String host);
    }

    /** Runs an action on the thread that owns the views. */
    public interface Dispatcher {
        void post(Runnable action);
    }

    public interface Listener {
        void onStage(Stage stage, String message);
    }

    private static final int PROBE_ATTEMPTS = 3;
    private static final int PAIR_ATTEMPTS = 3;
    private static final int PROBE_TIMEOUT_MS = 6000;
    private static final long[] BACKOFF_MS = {1500L, 3000L};

    private final Prober prober;
    private final Sessions sessions;
    private final Dispatcher dispatcher;

    private volatile Stage stage = Stage.IDLE;
    private volatile String message = "";
    private volatile String host;
    private volatile String name;
    private volatile String mac;
    private volatile String fingerprint;
    private volatile PairingSession session;
    private volatile Listener listener;
    /** Bumped by cancel() and by every start(), so a late worker knows it is out of date. */
    private volatile int generation;
    private volatile long[] backoff = BACKOFF_MS;
    private volatile int probeAttempts = PROBE_ATTEMPTS;
    private volatile int pairAttempts = PAIR_ATTEMPTS;

    public PairingFlow(Prober prober, Sessions sessions, Dispatcher dispatcher) {
        this.prober = prober;
        this.sessions = sessions;
        this.dispatcher = dispatcher;
    }

    public Stage stage() {
        return stage;
    }

    public String message() {
        return message;
    }

    public String host() {
        return host;
    }

    public String name() {
        return name;
    }

    /** The TV's Wi-Fi MAC, or null when its certificate does not carry a usable one. */
    public String mac() {
        return mac;
    }

    /** SHA-256 of the TV's certificate: the identity a paired entry is remembered by. */
    public String fingerprint() {
        return fingerprint;
    }

    /** True while a pairing session is open and waiting for the code. */
    public boolean isCodeEntry() {
        return stage == Stage.CODE && session != null && !session.isClosed();
    }

    /** True while a pairing session object is open, in any stage. */
    public boolean sessionAlive() {
        PairingSession current = session;
        return current != null && !current.isClosed();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
        final Listener current = listener;
        if (current != null) {
            final Stage stageNow = stage;
            final String messageNow = message;
            dispatcher.post(new Runnable() {
                @Override
                public void run() {
                    current.onStage(stageNow, messageNow);
                }
            });
        }
    }

    /** Waits between attempts, in milliseconds. Used by the tests so they do not sleep for real. */
    public void setBackoffMillis(long... millis) {
        backoff = millis == null || millis.length == 0 ? BACKOFF_MS : millis.clone();
    }

    /** Limits how many times an address is probed and how often pairing is started again. */
    public void setAttempts(int probeAttempts, int pairAttempts) {
        this.probeAttempts = Math.max(1, probeAttempts);
        this.pairAttempts = Math.max(1, pairAttempts);
    }

    /**
     * Starts looking for the TV at this address.
     *
     * <p>Ignored while a session is already open: a stray tap, a re-selection or a discovery refresh
     * must never throw away a code the TV is already showing.
     */
    public void start(final String host, final String name, final boolean knownHost) {
        if (stage == Stage.PAIRING || stage == Stage.CODE) {
            return;
        }
        this.host = host;
        this.name = name;
        this.mac = null;
        this.fingerprint = null;
        final int mine = ++generation;
        setStage(Stage.CHECKING, "Checking " + host + "...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                checkThenPair(mine, host, name, knownHost);
            }
        }, "pairing-flow").start();
    }

    /** Sends the six characters. Ignored unless a session is open and waiting. */
    public void submit(final String code) {
        final PairingSession current = session;
        if (stage != Stage.CODE || current == null || current.isClosed()) {
            return;
        }
        final int mine = generation;
        final String hostNow = host;
        final String nameNow = name;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    current.finish(code);
                    closeQuietly(current);
                    session = null;
                    if (mine != generation) {
                        return;
                    }
                    setStage(Stage.PAIRED, "Paired");
                } catch (TvErrors.PairingRejectedException e) {
                    closeQuietly(current);
                    session = null;
                    if (mine != generation) {
                        return;
                    }
                    // A rejected code means the TV will not take this session again. Ask it for a
                    // new code instead of leaving a dead screen behind.
                    setStage(Stage.CHECKING, e.status == -1
                            ? "That code does not match this TV. Asking for a new one..."
                            : "The TV rejected the code. Asking for a new one...");
                    checkThenPair(mine, hostNow, nameNow, true);
                } catch (Throwable t) {
                    closeQuietly(current);
                    session = null;
                    if (mine != generation) {
                        return;
                    }
                    setStage(Stage.FAILED, "Pairing failed: " + describe(t)
                            + ". Try again, and keep the phone on the same Wi-Fi as the TV.");
                }
            }
        }, "pairing-submit").start();
    }

    /** Abandons the attempt and closes the session. Safe from any thread. */
    public void cancel() {
        generation++;
        PairingSession current = session;
        session = null;
        closeQuietly(current);
        setStage(Stage.IDLE, "");
    }

    private void checkThenPair(int mine, String host, String name, boolean knownHost) {
        DeviceProbe.Result probe = null;
        int probes = probeAttempts;
        for (int attempt = 1; attempt <= probes; attempt++) {
            if (mine != generation) {
                return;
            }
            probe = prober.probe(host, PROBE_TIMEOUT_MS);
            if (probe.status != DeviceProbe.Status.NO_SERVICE || attempt == probes) {
                break;
            }
            setStage(Stage.CHECKING, (knownHost
                    ? "Your TV is not answering at " + host + " yet. Trying again ("
                    : "Nothing answered at " + host + " yet. Trying again (")
                    + (attempt + 1) + " of " + probes + ")...");
            if (!sleep(backoff, attempt)) {
                return;
            }
        }
        if (mine != generation) {
            return;
        }
        if (probe.status == DeviceProbe.Status.NOT_ANDROID_TV) {
            setStage(Stage.FAILED, "That device is not an Android TV, so this app cannot control it.");
            return;
        }
        if (probe.status == DeviceProbe.Status.NO_SERVICE) {
            // Two different things look identical on the wire: an address that never belonged to
            // this TV, and a set that is asleep or has closed its pairing port. Only the first is a
            // reason to stop.
            if (!knownHost) {
                setStage(Stage.FAILED, "Nothing answered at " + host + ". Check the address is "
                        + "right, that the TV is on, and that the phone is on the same Wi-Fi.");
                return;
            }
            setStage(Stage.PAIRING, "Your TV is not answering at " + host + " right now. It may "
                    + "be asleep: wake it with its own remote, then try again.");
        }

        PairingSession current = null;
        int attempts = pairAttempts;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            if (mine != generation) {
                closeQuietly(current);
                return;
            }
            current = sessions.open(host);
            if (current == null) {
                setStage(Stage.FAILED, "Could not start pairing: the app could not open a session.");
                return;
            }
            try {
                setStage(Stage.PAIRING, attempt == 1
                        ? "Pairing with " + host + "..."
                        : "Pairing with " + host + " (attempt " + attempt + " of " + attempts + ")");
                current.begin();
                break;
            } catch (TvErrors.NoTvServiceException e) {
                closeQuietly(current);
                current = null;
                if (attempt == attempts) {
                    setStage(Stage.FAILED, "The TV is not answering at " + host + ". It may be "
                            + "asleep, or its address may have changed: pick it from the list, or "
                            + "type the address again.");
                    return;
                }
                setStage(Stage.PAIRING, "The TV's pairing service is not open yet. Trying again ("
                        + (attempt + 1) + " of " + attempts + ")...");
                if (!sleep(backoff, attempt)) {
                    return;
                }
            } catch (Throwable t) {
                closeQuietly(current);
                if (mine == generation) {
                    setStage(Stage.FAILED, "Could not start pairing: " + describe(t));
                }
                return;
            }
        }
        if (mine != generation) {
            closeQuietly(current);
            return;
        }
        session = current;
        ServerCertInfo info = current == null ? null : current.tvInfo();
        // Only a real MAC is kept: the certificate's dnQualifier can hold a description instead,
        // and storing that as the MAC is how a device name ends up labelled as an address.
        if (info != null && info.macAddress != null && info.macAddress.length() > 0) {
            mac = info.macAddress;
        }
        if (current != null) {
            fingerprint = current.fingerprint();
        }
        if (name == null || name.length() == 0) {
            this.name = info != null && info.name != null && info.name.length() > 0
                    ? info.name : "TV";
        }
        setStage(Stage.CODE, "Enter the six characters shown on the TV.");
    }

    private static void closeQuietly(PairingSession session) {
        if (session != null) {
            try {
                session.close();
            } catch (Throwable ignored) {
                // closing anyway
            }
        }
    }

    private boolean sleep(long[] table, int attempt) {
        long millis = table[Math.min(attempt - 1, table.length - 1)];
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static String describe(Throwable t) {
        String message = t == null ? null : t.getMessage();
        return message == null || message.length() == 0
                ? (t == null ? "unknown error" : t.getClass().getSimpleName())
                : message;
    }

    private void setStage(Stage stage, String message) {
        this.stage = stage;
        this.message = message == null ? "" : message;
        final Listener current = listener;
        if (current == null) {
            return;
        }
        final Stage stageNow = stage;
        final String messageNow = this.message;
        dispatcher.post(new Runnable() {
            @Override
            public void run() {
                Listener target = listener;
                if (target != null) {
                    target.onStage(stageNow, messageNow);
                }
            }
        });
    }
}
