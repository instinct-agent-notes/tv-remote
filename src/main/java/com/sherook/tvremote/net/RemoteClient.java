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
    /** How long a set that is booting from standby gets to finish starting. */
    private static final int START_WAIT_MS = 60000;
    /** How often the client nudges a starting set. */
    private static final int START_NUDGE_MS = 2000;
    private static final int READ_TIMEOUT_MS = 150000;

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

        void onDisconnected(Throwable cause);
    }

    /** Told when the TV shows or drops its text field. */
    public interface ImeListener {
        void onTextField(boolean focused, String label);
    }

    private ImeListener imeListener;
    private int imeCounter;
    private int textFieldCounter;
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
    private volatile boolean configured;
    private volatile DeviceInfo deviceInfo;
    private volatile int activeFeatures;
    private volatile boolean ready;
    private volatile int audioDeviceId;
    /** When the TV last told us about a text field (field 22) or answered an injected key. */
    /** The TV's IME counters: every injection must echo them or the set drops the text. */
    private final com.sherook.tvremote.app.ImeState ime = new com.sherook.tvremote.app.ImeState();
    /** True while the TV reports started=false: it is booting, not refusing. */
    private volatile boolean starting;
    private volatile long startingSince;
    private volatile long lastNudge;
    private volatile long textFieldSeenAt;
    private volatile boolean fieldAnnounced;
    /** How long a field announcement counts as current. */
    private static final long TEXT_FIELD_MEMORY_MS = 60000L;
    private volatile String tvError;

    public RemoteClient(String host, Identity identity, Listener listener) {
        this.host = host;
        this.identity = identity;
        this.listener = listener;
    }

    /** Overrides the remote port, for tests against a local endpoint. */
    public void setPortOverride(int port) {
        this.port = port;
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
            socket = Tls.connect(Tls.clientContext(identity), host, port, CONNECT_TIMEOUT_MS);
            ProtoLog.add("TLS ok, protocol " + socket.getSession().getProtocol());
        } catch (ConnectException | NoRouteToHostException | SocketTimeoutException e) {
            throw new TvErrors.NoTvServiceException(
                    "Nothing answered on port " + port + " at " + host, e);
        } catch (SSLException e) {
            throw new TvErrors.NotAndroidTvException(
                    "The TV refused the connection. It may need to be paired again.", e);
        } catch (GeneralSecurityException e) {
            throw new IOException("could not set up TLS", e);
        }
        socket.setSoTimeout(READ_TIMEOUT_MS);
        input = socket.getInputStream();
        output = socket.getOutputStream();
        closed = false;
        ime.reset();
        imeCounter = 0;
        textFieldCounter = 0;

        reader = new Thread(this::readLoop, "tv-remote-reader");
        reader.setDaemon(true);
        reader.start();

        long deadline = System.currentTimeMillis() + HANDSHAKE_TIMEOUT_MS;
        while (true) {
            if (ready && deviceInfo != null) {
                return deviceInfo;
            }
            if (tvError != null) {
                throw new IOException("the TV rejected the session: " + tvError);
            }
            if (closed) {
                throw new IOException("the TV closed the connection during setup");
            }
            long now = System.currentTimeMillis();
            if (starting) {
                // The set is booting from standby: its network stack answers before its remote
                // service is ready. Keep this socket, wait patiently, and nudge it now and then -
                // closing and reopening the connection every few seconds is what kept a waking TV
                // from ever finishing.
                if (now - startingSince > START_WAIT_MS) {
                    throw new SocketTimeoutException("The TV did not finish starting");
                }
                if (now - lastNudge > START_NUDGE_MS) {
                    lastNudge = now;
                    sendConfigure(RemoteMessages.CLIENT_FEATURES);
                }
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("interrupted while the TV was starting", e);
                }
                continue;
            }
            if (now > deadline) {
                break;
            }
            if (!configured && now > deadline - HANDSHAKE_TIMEOUT_MS + 3000) {
                // Some builds wait for the client to speak first; nudge them.
                sendConfigure(RemoteMessages.CLIENT_FEATURES);
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted while connecting", e);
            }
        }
        throw new SocketTimeoutException("the TV did not finish the remote handshake");
    }

    private void readLoop() {
        Throwable failure = null;
        final InputStream stream = input;
        if (stream == null) {
            return;
        }
        try {
            while (!closed) {
                byte[] frame = Proto.readDelimited(stream);
                if (frame == null) {
                    break;
                }
                handle(frame);
            }
        } catch (java.net.SocketTimeoutException quiet) {
            // The service pings every 5 seconds while a phone is active, but only about every two
            // minutes when the TV is idle. Silence is not a broken connection.
            ProtoLog.add("no traffic for " + (READ_TIMEOUT_MS / 1000) + "s, still open");
            if (!closed) {
                readLoop();
                return;
            }
        } catch (Throwable t) {
            failure = t;
            ProtoLog.add("reader stopped: " + t);
        } finally {
            closed = true;
            ready = false;
            ProtoLog.add("connection closed");
            if (listener != null) {
                listener.onDisconnected(failure);
            }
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
        send(RemoteMessages.imeKeyInject(ime.nextImeCounter(), ime.fieldCounter(), text,
                text.length(), text.length(), "TV Remote"));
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

    public void sendText(String text) throws IOException {
        String value = text == null ? "" : text;
        send(RemoteMessages.imeBatchEdit(ime.nextImeCounter(), ime.fieldCounter(), value,
                value.length(), value.length()));
    }

    /** Registers the phone as an available keyboard. Harmless if the TV ignores it. */
    public void sendImeKeyInject() throws IOException {
        send(RemoteMessages.imeKeyInject(ime.nextImeCounter(), ime.fieldCounter(), "", 0, 0,
                "TV Remote"));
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
                    starting = false;
                    ready = true;
                    if (imeOffered) {
                        // Register the phone as an available keyboard once the session is up.
                        sendQuietly(RemoteMessages.imeKeyInject(++imeCounter, "", 0, 0, "TV Remote"));
                    }
                    if (listener != null) {
                        listener.onReady(deviceInfo);
                    }
                } else {
                    // started=false: the set is up on the network but its remote service is still
                    // starting. This is not a failure and must not cost the socket.
                    if (!starting) {
                        starting = true;
                        startingSince = System.currentTimeMillis();
                        lastNudge = 0;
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
                textFieldSeenAt = System.currentTimeMillis();
                boolean focused = message.textFieldLabel != null
                        || (message.textFieldValue != null && message.textFieldValue.length() > 0)
                        || message.textFieldCounter > 0;
                ProtoLog.add("TV text field: focused=" + focused
                        + " label=" + message.textFieldLabel
                        + " value=" + message.textFieldValue);
                if (imeListener != null) {
                    imeListener.onTextField(focused, message.textFieldLabel);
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
            case RemoteMessages.F_IME_KEY_INJECT:
            case RemoteMessages.F_IME_BATCH_EDIT: {
                // Field 20 carries the set's IME counters. Echoing them is what makes the TV accept
                // the text: an injection with a stale counter is dropped without a word.
                boolean current = !message.hasImeCounters
                        || ime.accept(message.imeCounter, message.imeFieldCounter);
                if (!current) {
                    ProtoLog.add("TV sent an older IME edit; counters kept at " + ime.imeCounter()
                            + "/" + ime.fieldCounter());
                    break;
                }
                textFieldCounter = ime.fieldCounter();
                textFieldSeenAt = System.currentTimeMillis();
                ProtoLog.add("TV IME edit: counters " + ime.imeCounter() + "/" + ime.fieldCounter()
                        + (message.textFieldValue == null ? ""
                                : " value=\"" + message.textFieldValue + "\""));
                if (imeListener != null) {
                    // The set announced its field: this is the moment the typing sheet can open.
                    imeListener.onTextField(true, null);
                }
                break;
            }
            default:
                ProtoLog.add("TV sent unhandled field " + message.field);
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
