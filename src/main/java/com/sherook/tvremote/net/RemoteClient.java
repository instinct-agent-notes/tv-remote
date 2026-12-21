package com.sherook.tvremote.net;

import com.sherook.tvremote.proto.KeyCodes;
import com.sherook.tvremote.proto.Proto;
import com.sherook.tvremote.proto.RemoteMessages;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.security.GeneralSecurityException;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;

/**
 * A live remote connection to one TV (port 6466).
 *
 * <p>The TV drives the opening exchange: it sends {@code RemoteConfigure} with its model, vendor and
 * supported feature bits. The client answers with its own configure, activates the features both
 * sides support, and the TV then sends {@code RemoteStart}. After that the connection stays open:
 * the TV pings every few seconds and expects an answer, and key presses are fire-and-forget
 * messages on the same socket.
 */
public final class RemoteClient implements Closeable {
    public static final int REMOTE_PORT = 6466;

    private static final int CONNECT_TIMEOUT_MS = 6000;
    private static final int HANDSHAKE_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 150000;
    /**
     * How long a set that says {@code started=false} is given to finish booting.
     *
     * <p>The TV answers the handshake within the first second and then reports that it is not
     * started yet while it boots. Ten seconds is not enough for that; two minutes is, on the set
     * this was built for, whose screen comes on about a minute after its indicator lights.
     */
    private static final long BOOT_WAIT_MS = 120000L;
    /** How often the handshake looks again while the set is starting up. */
    private static final long BOOT_POLL_MS = 250L;

    /** What the TV reported about itself during the handshake. */
    public static final class DeviceInfo {
        public final String vendor;
        public final String model;
        public final String swVersion;
        public final int supportedFeatures;

        DeviceInfo(String vendor, String model, String swVersion, int supportedFeatures) {
            this.vendor = vendor;
            this.model = model;
            this.swVersion = swVersion;
            this.supportedFeatures = supportedFeatures;
        }

        public String displayName() {
            StringBuilder builder = new StringBuilder();
            if (vendor != null && vendor.length() > 0) {
                builder.append(vendor);
            }
            if (model != null && model.length() > 0) {
                if (builder.length() > 0) {
                    builder.append(' ');
                }
                builder.append(model);
            }
            return builder.length() == 0 ? "Android TV" : builder.toString();
        }
    }

    public interface Listener {
        void onReady(DeviceInfo device);

        void onVolume(int level, int max, boolean muted);

        void onPower(boolean on);

        /** The TV said {@code started=false}: it is booting and this session is being kept. */
        void onBooting();

        void onDisconnected(Throwable cause);
    }

    /** Told when the TV shows or drops its text field. */
    public interface ImeListener {
        void onTextField(boolean focused, String label, String value, boolean showRequest);
    }

    private ImeListener imeListener;
    /**
     * The TV's own IME counter, adopted from app_info.counter of the TV's field 20.
     *
     * <p>Text edits have to echo this, not a counter of our own: a stale or invented counter makes
     * the TV drop the edit without an error, which is exactly how "type and nothing appears" looks.
     */
    private int imeCounter;
    private boolean hasImeCounter;
    /** The TV's field counter, from field 20; the field-21 echo is only a fallback. */
    private int textFieldCounter;
    private boolean hasFieldCounter;
    /** Our own app_info.counter for the keyboard registration. Never used for text. */
    private int registrationCounter;
    /** The field counter the last edit carried, so the TV's echo can be compared with it. */
    private int lastEditFieldCounter = -1;
    /** The TV's field text as last reported (field 20 or 22), or as we last sent it. */
    private String tvFieldValue = "";
    private boolean imeOffered;

    private int port = REMOTE_PORT;
    private final String host;
    private final Identity identity;
    private final Listener listener;
    private final Object writeLock = new Object();
    /** Single thread for socket writes: a write from the UI thread is killed by Android. */
    private final java.util.concurrent.ExecutorService sender =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private volatile SSLSocket socket;
    private volatile InputStream input;
    private volatile OutputStream output;
    private Thread reader;
    private volatile boolean closed;
    /** The fingerprint this phone paired with, or empty for a TV that has none stored yet. */
    private volatile String expectedFingerprint = "";
    private volatile Tls.FingerprintRecorder fingerprintRecorder;
    /** True when the app closed this session itself: its reader must not report a disconnect. */
    private volatile boolean closedByUs;
    private volatile boolean configured;
    private volatile DeviceInfo deviceInfo;
    private volatile int activeFeatures;
    private volatile boolean ready;
    private volatile int audioDeviceId;
    /** When the TV last told us about a text field (field 22) or answered an injected key. */
    private volatile long textFieldSeenAt;
    private volatile boolean fieldAnnounced;
    /** How long a field announcement counts as current. */
    private static final long TEXT_FIELD_MEMORY_MS = 60000L;
    private volatile String tvError;
    /** Set when the TV said {@code started=false}: the set is booting, not refusing us. */
    private volatile boolean booting;
    private volatile long bootingSince;
    private long handshakeTimeoutMs = HANDSHAKE_TIMEOUT_MS;
    private long bootWaitMs = BOOT_WAIT_MS;
    /** Set by the wake path only: one POWER key once a session exists and the set is not started. */
    private volatile boolean powerOnBoot;
    private volatile boolean powerOnSent;

    public RemoteClient(String host, Identity identity, Listener listener) {
        this.host = host;
        this.identity = identity;
        this.listener = listener;
    }

    /** Pins this session to one TV. An empty fingerprint learns the first certificate seen. */
    public void setExpectedFingerprint(String fingerprint, Tls.FingerprintRecorder recorder) {
        this.expectedFingerprint = fingerprint == null ? "" : fingerprint;
        this.fingerprintRecorder = recorder;
    }

    /** Overrides the remote port, for tests against a local endpoint. */
    public void setPortOverride(int port) {
        this.port = port;
    }

    /**
     * Scales the waits down so a test does not sit for minutes. Nothing in the app calls these;
     * the real values are ten seconds for the handshake and three minutes for a booting set.
     */
    public void setHandshakeTimeoutMillis(long millis) {
        this.handshakeTimeoutMs = millis;
    }

    public void setBootWaitMillis(long millis) {
        this.bootWaitMs = millis;
    }

    /**
     * Asks for one POWER key as soon as a session is up, before the TV reports started=true.
     *
     * <p>Only the wake path calls this. A session the app opened by itself never sets it, so a
     * reconnect can never press power on a TV nobody asked to wake.
     */
    public void requestPowerOnBoot() {
        powerOnBoot = true;
        // The set may have reported started=false before the press arrived, for instance on a
        // session the app opened by itself. The key still goes out, once, on this socket.
        sendPowerOnce();
    }

    /** One POWER key, once per session, and only when the wake path asked for it. */
    private void sendPowerOnce() {
        if (!powerOnBoot || powerOnSent) {
            return;
        }
        if (output == null) {
            // No session yet: the handshake calls this again when the set reports started=false.
            return;
        }
        synchronized (this) {
            if (powerOnSent) {
                return;
            }
            powerOnSent = true;
        }
        try {
            sendKey(KeyCodes.POWER);
            ProtoLog.add("power key sent while started=false");
        } catch (IOException e) {
            ProtoLog.add("power key not sent: " + e.getClass().getSimpleName());
        }
    }

    /** True while the TV has told us it is still starting up. */
    public boolean isBooting() {
        return booting;
    }

    public DeviceInfo deviceInfo() {
        return deviceInfo;
    }

    public boolean isConnected() {
        return ready && !closed && socket != null && !socket.isClosed();
    }

    /** Connects, runs the feature handshake and waits until the TV says it is ready. */
    public DeviceInfo connect() throws IOException {
        ProtoLog.add("TLS connect " + host + ":" + port);
        try {
            socket = Tls.connect(
                    Tls.clientContext(identity, expectedFingerprint, fingerprintRecorder),
                    host, port, CONNECT_TIMEOUT_MS);
            ProtoLog.add("TLS ok, protocol " + socket.getSession().getProtocol());
        } catch (ConnectException | NoRouteToHostException | SocketTimeoutException e) {
            throw new TvErrors.NoTvServiceException(
                    "Nothing answered on port " + port + " at " + host, e);
        } catch (SSLException e) {
            if (hasCause(e, java.security.cert.CertificateException.class)) {
                // The pin did its job: something answered, and it is not the paired TV.
                throw new TvErrors.NotThePairedTvException(
                        "The TV at " + host + " is not the one this phone paired with", e);
            }
            throw new TvErrors.NotAndroidTvException(
                    "The TV refused the connection. It may need to be paired again.", e);
        } catch (GeneralSecurityException e) {
            throw new IOException("could not set up TLS", e);
        }
        socket.setSoTimeout(READ_TIMEOUT_MS);
        input = socket.getInputStream();
        output = socket.getOutputStream();
        closed = false;

        reader = new Thread(this::readLoop, "tv-remote-reader");
        reader.setDaemon(true);
        reader.start();

        long started = System.currentTimeMillis();
        long deadline = started + handshakeTimeoutMs;
        while (true) {
            long now = System.currentTimeMillis();
            if (ready && deviceInfo != null) {
                return deviceInfo;
            }
            if (tvError != null) {
                throw new IOException("the TV rejected the session: " + tvError);
            }
            if (closed) {
                throw new IOException("the TV closed the connection during setup");
            }
            if (!booting && now >= deadline) {
                // Nothing came back at all: the same ten seconds as before, unchanged.
                throw new SocketTimeoutException("the TV did not finish the remote handshake");
            }
            if (booting && now >= bootingSince + bootWaitMs) {
                // The set answered and said it was booting, and it never finished.
                throw new TvErrors.TvBootTimeoutException(
                        "the TV was still starting up after " + (bootWaitMs / 1000) + " seconds");
            }
            if (!configured && now > started + 3000) {
                // Some builds wait for the client to speak first; nudge them.
                sendConfigure(RemoteMessages.CLIENT_FEATURES);
            }
            try {
                // While the set boots, look again calmly; the socket stays exactly as it is, the
                // reader thread keeps answering pings, and no new TLS connection is opened.
                Thread.sleep(booting ? BOOT_POLL_MS : 50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted while connecting", e);
            }
        }
    }

    private static boolean hasCause(Throwable start, Class<? extends Throwable> type) {
        Throwable current = start;
        int guard = 0;
        while (current != null && guard++ < 10) {
            if (type.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void readLoop() {
        Throwable failure = null;
        final InputStream stream = input;
        if (stream == null) {
            return;
        }
        try {
            while (!closed) {
                boolean[] partial = new boolean[1];
                byte[] frame;
                try {
                    frame = Proto.readDelimited(stream, partial);
                } catch (java.net.SocketTimeoutException quiet) {
                    if (partial[0]) {
                        // Half a message was consumed. Every later byte would be read as if it were
                        // the start of a frame, so the session is finished, not idle.
                        throw new IOException("the TV stopped in the middle of a message", quiet);
                    }
                    // The service pings every 5 seconds while a phone is active, but only about
                    // every two minutes when the TV is idle. Silence is not a broken connection.
                    ProtoLog.add("no traffic for " + (READ_TIMEOUT_MS / 1000) + "s, still open");
                    continue;
                }
                if (frame == null) {
                    break;
                }
                handle(frame);
            }
        } catch (Throwable t) {
            failure = t;
            ProtoLog.add("reader stopped: " + t);
        } finally {
            boolean wasOpen = !closed;
            closed = true;
            ready = false;
            ProtoLog.add("connection closed");
            // One report per session, and never one for a close the app asked for.
            if (wasOpen && !closedByUs && listener != null) {
                listener.onDisconnected(failure);
            }
        }
    }

    /**
     * Ends this session because writing to it failed.
     *
     * <p>A failed write used to be logged and forgotten: the socket stayed open, the app said
     * "Connected" and every later key press vanished. A dead connection has to look dead.
     */
    private void failSession(Throwable cause) {
        if (closed) {
            return;
        }
        closed = true;
        ready = false;
        SSLSocket taken;
        synchronized (this) {
            taken = socket;
            socket = null;
            input = null;
            output = null;
        }
        SocketCloser.closeQuietly(taken);
        ProtoLog.add("write failed, session ended: " + cause);
        if (!closedByUs && listener != null) {
            listener.onDisconnected(cause);
        }
    }

    public void setImeListener(ImeListener listener) {
        this.imeListener = listener;
    }

    /** True when the TV said it accepts the IME bridge. */
    public boolean supportsIme() {
        return imeOffered;
    }

    /**
     * Sends the whole text field to the TV, with the caret at the end.
     *
     * <p>This is what a phone IME does: the TV's field mirrors the phone's, so deleting characters
     * works as well as adding them.
     */
    /**
     * Sends one typed character to the TV's focused field.
     *
     * <p>Field 20 (RemoteImeKeyInject) is the per-keystroke channel: the TV's field takes the text as
     * it is typed, so nothing has to wait for a send button.
     */
    public void typeCharacter(String text) throws IOException {
        if (text == null || text.length() == 0) {
            return;
        }
        // A fragment appended to the TV's field, sent as a replacement of the whole field.
        sendText(tvFieldValue + text);
    }

    /** True when the TV has told us it has a field open recently. */
    public boolean hasTextField() {
        long seen = textFieldSeenAt;
        return seen > 0 && System.currentTimeMillis() - seen < TEXT_FIELD_MEMORY_MS;
    }

    /** The field counter the TV gave us, or 0 when it never announced a field. */
    public int textFieldCounter() {
        return textFieldCounter;
    }

    /**
     * Sends the field's complete new text as a replacement of what the TV has.
     *
     * <p>The edit names the range it replaces: start 0, end the length of the TV's field as last
     * reported, value the whole new text. An edit at the end of the field is an insert, which made
     * every keystroke append the entire value again.
     */
    public void sendText(String text) throws IOException {
        String value = text == null ? "" : text;
        int ime = imeCounter;
        int field = textFieldCounter;
        int end = tvFieldValue.length();
        lastEditFieldCounter = field;
        ProtoLog.add("text edit: ime_counter=" + ime + " field_counter=" + field
                + " replace 0.." + end + " with " + value.length() + " chars"
                + (hasFieldCounter ? "" : " (the TV has not told us a field counter yet)"));
        send(RemoteMessages.imeBatchEdit(ime, field, value, 0, end));
        tvFieldValue = value;
    }

    /** Registers the phone as an available keyboard. Harmless if the TV ignores it. */
    public void sendImeKeyInject() throws IOException {
        send(RemoteMessages.imeKeyInject(++registrationCounter, "", 0, 0, "TV Remote"));
    }

    private void handle(byte[] frame) throws IOException {
        RemoteMessages.Parsed message = RemoteMessages.parse(frame);
        ProtoLog.add("recv field " + message.field + " (" + frame.length + " bytes)");
        switch (message.field) {
            case RemoteMessages.F_CONFIGURE: {
                configured = true;
                int agreed = RemoteMessages.negotiated(message.supportedFeatures);
                if ((agreed & RemoteMessages.FEATURE_KEY) == 0) {
                    ProtoLog.add("WARNING: the TV does not offer the KEY feature; key presses will be ignored");
                }
                deviceInfo = new DeviceInfo(message.vendor, message.model, message.swVersion,
                        message.supportedFeatures);
                imeOffered = (message.supportedFeatures & RemoteMessages.FEATURE_IME) != 0;
                ProtoLog.add("TV configure: features=" + message.supportedFeatures
                        + " (" + RemoteMessages.describe(message.supportedFeatures) + ")"
                        + " vendor=" + message.vendor + " model=" + message.model
                        + " sw=" + message.swVersion);
                ProtoLog.add("we request " + agreed + " (" + RemoteMessages.describe(agreed) + ")"
                        + " and decline " + (message.supportedFeatures & ~agreed)
                        + " (" + RemoteMessages.describe(message.supportedFeatures & ~agreed) + ")");
                // Answer with our configure only. The TV sends SetActive once the features are
                // ready; answering early is what the service treats as a protocol error.
                sendConfigure(agreed);
                break;
            }
            case RemoteMessages.F_SET_ACTIVE:
                ProtoLog.add("TV set active: features=" + message.activeFeatures);
                sendSetActive(activeFeatures);
                break;
            case RemoteMessages.F_START:
                ProtoLog.add("TV start: started=" + message.started);
                if (message.started) {
                    if (powerOnSent) {
                        ProtoLog.add("started=true after the power key");
                    }
                    ready = true;
                    if (imeOffered) {
                        // Register the phone as an available keyboard once the session is up.
                        sendQuietly(RemoteMessages.imeKeyInject(++registrationCounter, "", 0, 0,
                                "TV Remote"));
                    }
                    if (listener != null) {
                        listener.onReady(deviceInfo);
                    }
                } else {
                    // started=false is the set saying it is booting, not that it refused us. This
                    // session is kept open and the handshake waits for it instead of reconnecting.
                    // The wake packet brought the set's network stack up; this is the one key press
                    // that asks it to finish powering on. Sent once, on this socket.
                    sendPowerOnce();
                    if (!booting) {
                        booting = true;
                        bootingSince = System.currentTimeMillis();
                        if (listener != null) {
                            listener.onBooting();
                        }
                    }
                    if (listener != null) {
                        listener.onPower(false);
                    }
                }
                break;
            case RemoteMessages.F_PING_REQUEST:
                send(RemoteMessages.pingResponse(message.pingValue));
                break;
            case RemoteMessages.F_ERROR:
                tvError = "code " + message.errorCode
                        + (message.errorMessage == null ? "" : " (" + message.errorMessage + ")");
                ProtoLog.add("TV error: " + tvError);
                close();
                break;
            case RemoteMessages.F_IME_SHOW_REQUEST: {
                textFieldCounter = message.textFieldCounter;
                if (message.textFieldValue != null) {
                    tvFieldValue = message.textFieldValue;
                }
                textFieldSeenAt = System.currentTimeMillis();
                boolean focused = message.textFieldLabel != null
                        || (message.textFieldValue != null && message.textFieldValue.length() > 0)
                        || message.textFieldCounter > 0;
                ProtoLog.add("TV text field: focused=" + focused
                        + " label=" + message.textFieldLabel
                        + " value=" + message.textFieldValue);
                if (imeListener != null) {
                    imeListener.onTextField(focused, message.textFieldLabel,
                            message.textFieldValue, true);
                }
                break;
            }
            case RemoteMessages.F_SET_VOLUME_LEVEL:
                audioDeviceId = message.audioDeviceId;
                ProtoLog.add("TV volume: device=" + message.audioDeviceId
                        + " level=" + message.volumeLevel + "/" + message.volumeMax
                        + " muted=" + message.volumeMuted);
                if (listener != null) {
                    listener.onVolume(message.volumeLevel, message.volumeMax, message.volumeMuted);
                }
                break;
            case RemoteMessages.F_IME_KEY_INJECT: {
                // The TV's live IME state. app_info.counter and text_field_status.counter_field
                // are the values text edits must echo; the same numbers in a field-21 echo are a
                // stale placeholder, so they are only a fallback.
                if (message.hasImeCounter && message.imeCounter > 0) {
                    imeCounter = message.imeCounter;
                    hasImeCounter = true;
                }
                if (message.hasFieldCounter && message.textFieldCounter > 0) {
                    textFieldCounter = message.textFieldCounter;
                    hasFieldCounter = true;
                }
                if (message.textFieldValue != null) {
                    tvFieldValue = message.textFieldValue;
                }
                ProtoLog.add("TV IME state: ime_counter=" + message.imeCounter
                        + " field_counter=" + message.textFieldCounter
                        + " value=" + (message.textFieldValue == null ? 0
                                : message.textFieldValue.length()) + " chars");
                textFieldSeenAt = System.currentTimeMillis();
                if (imeListener != null && !fieldAnnounced) {
                    fieldAnnounced = true;
                    imeListener.onTextField(true, message.textFieldLabel,
                            message.textFieldValue, false);
                }
                break;
            }
            case RemoteMessages.F_IME_BATCH_EDIT: {
                if (message.hasBatchCounters) {
                    if (!hasImeCounter && message.batchImeCounter > 0) {
                        imeCounter = message.batchImeCounter;
                        hasImeCounter = true;
                    }
                    if (!hasFieldCounter) {
                        textFieldCounter = message.batchFieldCounter;
                        hasFieldCounter = true;
                    }
                    boolean advanced = lastEditFieldCounter >= 0
                            && message.batchFieldCounter != lastEditFieldCounter;
                    ProtoLog.add("TV echoed batch edit: field_counter=" + message.batchFieldCounter
                            + " (last edit used " + lastEditFieldCounter + ")"
                            + (lastEditFieldCounter < 0 ? ""
                                    : advanced ? " - advanced, the TV took it"
                                            : " - unchanged, the TV did not take it"));
                }
                textFieldSeenAt = System.currentTimeMillis();
                if (imeListener != null && !fieldAnnounced) {
                    fieldAnnounced = true;
                    imeListener.onTextField(true, null, null, false);
                }
                break;
            }
            default:
                ProtoLog.add("TV sent unhandled field " + message.field + " (" + frame.length
                        + " bytes)");
                break;
        }
    }

    private void sendConfigure(int features) {
        activeFeatures = features;
        sendQuietly(RemoteMessages.configure(features));
    }

    private void sendSetActive(int features) {
        sendQuietly(RemoteMessages.setActive(features));
    }

    private void sendQuietly(byte[] message) {
        try {
            send(message);
        } catch (IOException e) {
            closed = true;
        }
    }

    /**
     * Queues one message for the socket.
     *
     * <p>Writes never happen on the calling thread. On Android a socket write from the UI thread
     * throws NetworkOnMainThreadException, which is how a remote can look connected while every
     * press is silently thrown away.
     */
    private void send(final byte[] message) throws IOException {
        if (output == null) {
            throw new IOException("the connection to the TV is closed");
        }
        ProtoLog.add("queue " + describe(message));
        try {
            sender.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        synchronized (writeLock) {
                            if (output == null || closed) {
                                return;
                            }
                            Proto.writeDelimited(output, message);
                        }
                    } catch (Throwable t) {
                        ProtoLog.add("write failed: " + t);
                        failSession(t);
                    }
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            throw new IOException("the connection to the TV is closed", e);
        }
    }

    /** Field number of an outgoing message, for the log. */
    private static String describe(byte[] message) {
        try {
            return "field " + RemoteMessages.parse(message).field + " (" + message.length + " bytes)";
        } catch (IOException e) {
            return "message (" + message.length + " bytes)";
        }
    }

    /** Sends one key press. The protocol has no acknowledgement, so this returns immediately. */
    public void sendKey(int keyCode) throws IOException {
        ProtoLog.add("key " + KeyCodes.name(keyCode));
        send(RemoteMessages.key(keyCode, KeyCodes.DIRECTION_SHORT));
    }

    /** The audio device id from the TV's last volume message, 0 when none arrived yet. */
    public int audioDeviceId() {
        return audioDeviceId;
    }

    /** Sends a key with an explicit direction, used by the diagnostics test. */
    public void sendKeyWithDirection(int keyCode, int direction) throws IOException {
        ProtoLog.add("key " + KeyCodes.name(keyCode) + " direction " + direction);
        send(RemoteMessages.key(keyCode, direction));
    }

    /** Sends a long-press start or end, used for held arrows. */
    public void sendKey(int keyCode, int direction) throws IOException {
        send(RemoteMessages.key(keyCode, direction));
    }

    public void volumeUp() throws IOException {
        sendKey(KeyCodes.VOLUME_UP);
    }

    public void volumeDown() throws IOException {
        sendKey(KeyCodes.VOLUME_DOWN);
    }

    public void channelUp() throws IOException {
        sendKey(KeyCodes.CHANNEL_UP);
    }

    public void channelDown() throws IOException {
        sendKey(KeyCodes.CHANNEL_DOWN);
    }

    public void launchApp(String appLink) throws IOException {
        send(RemoteMessages.launchApp(appLink));
    }

    /**
     * Ends the session. Safe from any thread and safe to call twice: the socket is detached here and
     * closed on a background thread, because closing a TLS socket writes its queued records out and
     * that write is not allowed on the UI thread.
     */
    @Override
    public void close() {
        closedByUs = true;
        closed = true;
        sender.shutdownNow();
        SSLSocket taken;
        synchronized (this) {
            taken = socket;
            socket = null;
            input = null;
            output = null;
        }
        SocketCloser.closeQuietly(taken);
    }
}
