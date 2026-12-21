package com.sherook.tvremote;

import com.sherook.tvremote.app.TvConnection;
import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.RemoteClient;
import com.sherook.tvremote.net.TvErrors;
import com.sherook.tvremote.proto.KeyCodes;
import com.sherook.tvremote.proto.Proto;
import com.sherook.tvremote.proto.RemoteMessages;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * The set answers, says {@code started=false} and boots for a while.
 *
 * <p>A TV in that state is not refusing the phone: it is starting up. These tests hold the session
 * through that window instead of reconnecting, and check that the status line never shows the
 * exception's own text.
 */
public class RemoteBootHoldTest {
    private static final int TV_FEATURES = RemoteMessages.FEATURE_PING | RemoteMessages.FEATURE_KEY
            | RemoteMessages.FEATURE_POWER;

    /** The mock says it is booting, then starts. */
    private static final int BOOT_THEN_READY = 0;
    /** The mock says it is booting and never starts. */
    private static final int BOOT_FOREVER = 1;
    /** The mock accepts the connection and says nothing at all. */
    private static final int SILENT = 2;

    private SSLServerSocket serverSocket;
    private Thread serverThread;
    private final AtomicReference<Throwable> serverFailure = new AtomicReference<Throwable>();
    private final AtomicInteger accepts = new AtomicInteger();
    /** Set by the pin test: the mock is expected to have its handshake refused. */
    private volatile boolean expectRefusal;
    private final AtomicInteger bootSignals = new AtomicInteger();
    /** Key codes the mock TV received after it reported started=true: must always be empty. */
    private final java.util.List<Integer> keysAfterStart =
            java.util.Collections.synchronizedList(new java.util.ArrayList<Integer>());
    /** Key codes the mock TV received while it was booting. */
    private final java.util.List<Integer> keysWhileBooting =
            java.util.Collections.synchronizedList(new java.util.ArrayList<Integer>());
    private final CountDownLatch ready = new CountDownLatch(1);
    /** What the phone's own text edit carried, captured by the mock TV. */
    private final java.util.concurrent.atomic.AtomicInteger echoedImeCounter =
            new java.util.concurrent.atomic.AtomicInteger(-1);
    private final java.util.concurrent.atomic.AtomicInteger echoedFieldCounter =
            new java.util.concurrent.atomic.AtomicInteger(-1);
    private final java.util.concurrent.atomic.AtomicInteger editStart =
            new java.util.concurrent.atomic.AtomicInteger(-1);
    private final java.util.concurrent.atomic.AtomicInteger editEnd =
            new java.util.concurrent.atomic.AtomicInteger(-1);
    private final java.util.concurrent.atomic.AtomicReference<String> editValue =
            new java.util.concurrent.atomic.AtomicReference<String>("");

    @Before
    public void startServer() throws Exception {
        Identity serverIdentity = TestData.serverIdentity();
        serverSocket = (SSLServerSocket) TestData.serverContext(serverIdentity)
                .getServerSocketFactory().createServerSocket(0);
        serverSocket.setWantClientAuth(true);
        serverSocket.setSoTimeout(15000);
    }

    @After
    public void stopServer() throws Exception {
        if (serverSocket != null) {
            serverSocket.close();
        }
        if (serverThread != null) {
            serverThread.join(8000);
        }
        if (serverFailure.get() != null) {
            throw new AssertionError("mock TV failed", serverFailure.get());
        }
    }

    private void serve(final int mode, final long bootMillis) {
        serverThread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    SSLSocket socket = (SSLSocket) serverSocket.accept();
                    accepts.incrementAndGet();
                    socket.setSoTimeout(15000);
                    InputStream in = socket.getInputStream();
                    OutputStream out = socket.getOutputStream();
                    if (mode == SILENT) {
                        // Complete TLS so the phone really is connected, then say nothing at all.
                        socket.startHandshake();
                        Thread.sleep(3000);
                        socket.close();
                        return;
                    }
                    Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                            RemoteMessages.F_CONFIGURE,
                            Proto.build(configure -> {
                                Proto.writeInt(configure, 1, TV_FEATURES);
                                Proto.writeMessage(configure, 2, Proto.build(info -> {
                                    Proto.writeString(info, 1, "B7K");
                                    Proto.writeString(info, 2, "TCL");
                                    Proto.writeString(info, 6, "7.0.1");
                                }));
                            }))));
                    Proto.readDelimited(in);
                    Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                            RemoteMessages.F_SET_ACTIVE,
                            Proto.build(active -> Proto.writeInt(active, 1, TV_FEATURES)))));
                    Proto.readDelimited(in);
                    // The set is up enough to talk, and says it is not started yet.
                    Proto.writeDelimited(out, startFrame(false));
                    if (mode == BOOT_FOREVER) {
                        Thread.sleep(6000);
                        socket.close();
                        return;
                    }
                    // While the set boots, watch what the phone writes: this is where a power key
                    // would arrive, before started=true.
                    socket.setSoTimeout(200);
                    long until = System.currentTimeMillis() + bootMillis;
                    while (System.currentTimeMillis() < until) {
                        try {
                            byte[] frame = Proto.readDelimited(in);
                            if (frame == null) {
                                break;
                            }
                            RemoteMessages.Parsed message = RemoteMessages.parse(frame);
                            if (message.field == RemoteMessages.F_KEY_INJECT) {
                                keysWhileBooting.add(message.keyCode);
                            }
                        } catch (java.net.SocketTimeoutException quiet) {
                            // Nothing written yet; keep watching.
                        }
                    }
                    socket.setSoTimeout(15000);
                    Proto.writeDelimited(out, startFrame(true));
                    // After started=true the phone must stop: no key, no second configure, nothing.
                    socket.setSoTimeout(200);
                    long after = System.currentTimeMillis() + 700;
                    while (System.currentTimeMillis() < after) {
                        try {
                            byte[] frame = Proto.readDelimited(in);
                            if (frame == null) {
                                break;
                            }
                            RemoteMessages.Parsed message = RemoteMessages.parse(frame);
                            if (message.field == RemoteMessages.F_KEY_INJECT) {
                                keysAfterStart.add(message.keyCode);
                            }
                        } catch (java.net.SocketTimeoutException quiet) {
                            // Silence is exactly what is expected here.
                        }
                    }
                    socket.close();
                } catch (Throwable t) {
                    if (!expectRefusal) {
                        serverFailure.set(t);
                    }
                }
            }
        }, "mock-tv-boot");
        serverThread.start();
    }

    /** Serves one session that reports the TV's IME counters and records what the phone echoes. */
    private void serveImeCounters() {
        serverThread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    SSLSocket socket = (SSLSocket) serverSocket.accept();
                    accepts.incrementAndGet();
                    socket.setSoTimeout(15000);
                    InputStream in = socket.getInputStream();
                    OutputStream out = socket.getOutputStream();
                    Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                            RemoteMessages.F_CONFIGURE,
                            Proto.build(configure -> {
                                Proto.writeInt(configure, 1, TV_FEATURES);
                                Proto.writeMessage(configure, 2, Proto.build(info -> {
                                    Proto.writeString(info, 1, "B7K");
                                    Proto.writeString(info, 2, "TCL");
                                    Proto.writeString(info, 6, "7.0.1");
                                }));
                            }))));
                    Proto.readDelimited(in);
                    Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                            RemoteMessages.F_SET_ACTIVE,
                            Proto.build(active -> Proto.writeInt(active, 1, TV_FEATURES)))));
                    Proto.readDelimited(in);
                    Proto.writeDelimited(out, startFrame(true));
                    // The TV's own IME state: these are the counters an edit has to echo.
                    Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                            RemoteMessages.F_IME_KEY_INJECT,
                            Proto.build(inject -> {
                                Proto.writeMessage(inject, 1, Proto.build(appInfo -> {
                                    Proto.writeInt(appInfo, 1, 41);
                                    Proto.writeString(appInfo, 10, "TV Remote");
                                }));
                                Proto.writeMessage(inject, 2, Proto.build(status -> {
                                    Proto.writeInt(status, 1, 7);
                                    Proto.writeString(status, 2, "abc");
                                }));
                            }))));
                    socket.setSoTimeout(4000);
                    long until = System.currentTimeMillis() + 4000;
                    while (System.currentTimeMillis() < until) {
                        byte[] frame = Proto.readDelimited(in);
                        if (frame == null) {
                            break;
                        }
                        RemoteMessages.Parsed message = RemoteMessages.parse(frame);
                        if (message.field == RemoteMessages.F_IME_BATCH_EDIT) {
                            echoedImeCounter.set(message.batchImeCounter);
                            echoedFieldCounter.set(message.batchFieldCounter);
                            readEdit(frame);
                            break;
                        }
                    }
                    socket.close();
                } catch (Throwable t) {
                    serverFailure.set(t);
                }
            }
        }, "mock-tv-ime");
        serverThread.start();
    }

    /** Reads start, end and value out of a RemoteImeBatchEdit the phone sent. */
    private void readEdit(byte[] frame) throws java.io.IOException {
        com.sherook.tvremote.proto.Cursor outer = new com.sherook.tvremote.proto.Cursor(frame);
        outer.nextField();
        com.sherook.tvremote.proto.Cursor batch = outer.readMessage();
        while (batch.hasMore()) {
            int f = batch.nextField();
            if (f != 3) {
                batch.skip();
                continue;
            }
            com.sherook.tvremote.proto.Cursor edit = batch.readMessage();
            while (edit.hasMore()) {
                int g = edit.nextField();
                if (g != 2) {
                    edit.skip();
                    continue;
                }
                com.sherook.tvremote.proto.Cursor object = edit.readMessage();
                while (object.hasMore()) {
                    int h = object.nextField();
                    if (h == 1) {
                        editStart.set(object.readInt());
                    } else if (h == 2) {
                        editEnd.set(object.readInt());
                    } else if (h == 3) {
                        editValue.set(object.readString());
                    } else {
                        object.skip();
                    }
                }
            }
        }
    }

    private static byte[] startFrame(final boolean started) {
        return Proto.build(frame -> Proto.writeMessage(frame, RemoteMessages.F_START,
                Proto.build(start -> Proto.writeBool(start, 1, started))));
    }

    private RemoteClient client() throws Exception {
        RemoteClient remote = new RemoteClient("127.0.0.1", TestData.clientIdentity(),
                new RemoteClient.Listener() {
                    @Override
                    public void onReady(RemoteClient.DeviceInfo device) {
                        ready.countDown();
                    }

                    @Override
                    public void onVolume(int level, int max, boolean muted) {
                    }

                    @Override
                    public void onPower(boolean on) {
                    }

                    @Override
                    public void onBooting() {
                        bootSignals.incrementAndGet();
                    }

                    @Override
                    public void onDisconnected(Throwable cause) {
                    }
                });
        remote.setPortOverride(serverSocket.getLocalPort());
        return remote;
    }

    @Test
    public void aBootingSetKeepsOneSessionUntilItStarts() throws Exception {
        serve(BOOT_THEN_READY, 1200);
        RemoteClient remote = client();
        // Shorter than the boot: without the hold this handshake gives up at 500 ms.
        remote.setHandshakeTimeoutMillis(500);
        remote.setBootWaitMillis(5000);
        RemoteClient.DeviceInfo info = remote.connect();
        assertNotNull("the session must survive the boot and report the device", info);
        assertEquals("B7K", info.model);
        assertTrue("the TV must have reported that it is starting up", bootSignals.get() >= 1);
        assertEquals("the socket must never be reopened while the set boots", 1, accepts.get());
        remote.close();
    }

    @Test
    public void aSetThatNeverStartsEndsWithOnePlainSentence() throws Exception {
        serve(BOOT_FOREVER, 0);
        RemoteClient remote = client();
        remote.setHandshakeTimeoutMillis(300);
        remote.setBootWaitMillis(600);
        try {
            remote.connect();
            fail("a set that never starts must not be reported as ready");
        } catch (TvErrors.TvBootTimeoutException expected) {
            String sentence = TvConnection.plainFor(expected);
            assertFalse("no raw exception text: " + sentence,
                    sentence.contains("java.") || sentence.contains("Exception")
                            || sentence.contains("socket"));
            assertTrue("a plain sentence, not a code: " + sentence,
                    sentence.endsWith(".") && sentence.length() > 20);
        }
        assertEquals("the socket must never be reopened while the set boots", 1, accepts.get());
        remote.close();
    }

    @Test
    public void aSilentSetStillFailsOnTheHandshakeTimeout() throws Exception {
        serve(SILENT, 0);
        RemoteClient remote = client();
        remote.setHandshakeTimeoutMillis(400);
        remote.setBootWaitMillis(5000);
        try {
            remote.connect();
            fail("a set that says nothing must not be reported as ready");
        } catch (TvErrors.TvBootTimeoutException wrong) {
            fail("the patient wait must only apply to a set that said started=false");
        } catch (java.net.SocketTimeoutException expected) {
            assertEquals("The TV did not answer in time.", TvConnection.plainFor(expected));
        }
        remote.close();
    }

    @Test
    public void onePowerKeyIsSentWhileTheSetIsStartingUp() throws Exception {
        serve(BOOT_THEN_READY, 1200);
        RemoteClient remote = client();
        remote.setHandshakeTimeoutMillis(500);
        remote.setBootWaitMillis(5000);
        remote.requestPowerOnBoot();
        RemoteClient.DeviceInfo info = remote.connect();
        assertNotNull(info);
        assertEquals("exactly one key press, and it is power", 1, keysWhileBooting.size());
        assertEquals(Integer.valueOf(KeyCodes.POWER), keysWhileBooting.get(0));
        remote.close();
    }

    @Test
    public void noPowerKeyIsSentWhenTheWakePathDidNotAsk() throws Exception {
        serve(BOOT_THEN_READY, 1200);
        RemoteClient remote = client();
        remote.setHandshakeTimeoutMillis(500);
        remote.setBootWaitMillis(5000);
        remote.connect();
        assertEquals("a session the app opened by itself must never press a key",
                0, keysWhileBooting.size());
        remote.close();
    }

    @Test
    public void nothingIsSentOrReopenedAfterTheTvStarts() throws Exception {
        serve(BOOT_THEN_READY, 600);
        RemoteClient remote = client();
        remote.setHandshakeTimeoutMillis(500);
        remote.setBootWaitMillis(5000);
        remote.requestPowerOnBoot();
        assertNotNull(remote.connect());
        assertEquals("one session, never reopened", 1, accepts.get());
        assertEquals("one key while booting", 1, keysWhileBooting.size());
        Thread.sleep(400);
        assertEquals("no key at all after started=true", 0, keysAfterStart.size());
        assertEquals("still one session after started=true", 1, accepts.get());
        remote.close();
    }

    @Test
    public void aPressWhileTheSetIsAlreadyBootingSendsTheKeyAtOnce() throws Exception {
        serve(BOOT_THEN_READY, 1500);
        final RemoteClient remote = client();
        remote.setHandshakeTimeoutMillis(500);
        remote.setBootWaitMillis(5000);
        final java.util.concurrent.CountDownLatch connected = new java.util.concurrent.CountDownLatch(1);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    remote.connect();
                } catch (Exception ignored) {
                    // The mock closes the socket at the end; the assertion is about the key.
                } finally {
                    connected.countDown();
                }
            }
        }, "connect").start();
        // The set has reported started=false by now; the press arrives afterwards.
        long until = System.currentTimeMillis() + 2000;
        while (!remote.isBooting() && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }
        assertTrue("the set must be booting before the press", remote.isBooting());
        remote.requestPowerOnBoot();
        until = System.currentTimeMillis() + 1500;
        while (keysWhileBooting.isEmpty() && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }
        assertEquals("the key goes out even though the session was already open",
                1, keysWhileBooting.size());
        assertEquals(Integer.valueOf(KeyCodes.POWER), keysWhileBooting.get(0));
        connected.await(3, java.util.concurrent.TimeUnit.SECONDS);
        remote.close();
    }

    /** A TV that presents a different certificate is refused, not silently trusted. */
    @Test
    public void aDifferentCertificateIsRefused() throws Exception {
        expectRefusal = true;
        serve(BOOT_THEN_READY, 200);
        RemoteClient remote = client();
        remote.setExpectedFingerprint("00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF", null);
        remote.setHandshakeTimeoutMillis(2000);
        try {
            remote.connect();
            fail("a certificate that is not the pinned one must be refused");
        } catch (TvErrors.NotThePairedTvException expected) {
            String sentence = TvConnection.plainFor(expected);
            assertTrue("plain sentence, no code: " + sentence,
                    sentence.contains("paired") && !sentence.contains("Exception"));
        }
        remote.close();
    }

    /** A TV paired before fingerprints were stored is pinned on first sight, not refused. */
    @Test
    public void aTvWithNoStoredFingerprintIsPinnedOnFirstSight() throws Exception {
        serve(BOOT_THEN_READY, 200);
        final java.util.concurrent.atomic.AtomicReference<String> learned =
                new java.util.concurrent.atomic.AtomicReference<String>();
        RemoteClient remote = client();
        remote.setExpectedFingerprint("", new com.sherook.tvremote.net.Tls.FingerprintRecorder() {
            @Override
            public void remember(String fingerprint) {
                learned.set(fingerprint);
            }
        });
        remote.setHandshakeTimeoutMillis(2000);
        assertNotNull("the existing pairing must keep working", remote.connect());
        assertNotNull("the fingerprint must be learned so it can be pinned", learned.get());
        assertTrue("a real fingerprint, not an empty one", learned.get().length() > 20);
        remote.close();
    }

    /** A write to a dead socket must end the session, not be logged and forgotten. */
    @Test
    public void aDeadSocketStopsLookingAlive() throws Exception {
        serve(BOOT_THEN_READY, 300);
        final java.util.concurrent.CountDownLatch disconnected =
                new java.util.concurrent.CountDownLatch(1);
        RemoteClient remote = new RemoteClient("127.0.0.1", TestData.clientIdentity(),
                new RemoteClient.Listener() {
                    @Override
                    public void onReady(RemoteClient.DeviceInfo device) {
                    }

                    @Override
                    public void onVolume(int level, int max, boolean muted) {
                    }

                    @Override
                    public void onPower(boolean on) {
                    }

                    @Override
                    public void onBooting() {
                    }

                    @Override
                    public void onDisconnected(Throwable cause) {
                        disconnected.countDown();
                    }
                });
        remote.setPortOverride(serverSocket.getLocalPort());
        remote.setHandshakeTimeoutMillis(500);
        remote.setBootWaitMillis(5000);
        assertNotNull(remote.connect());
        // The mock closes the socket; give it time, then write into the closed connection.
        assertTrue("the reader must report the end", disconnected.await(5, java.util.concurrent.TimeUnit.SECONDS));
        assertTrue("a dead session must not claim to be connected", !remote.isConnected());
        remote.close();
    }

    /**
     * One more character must replace the whole field, not insert at its end.
     *
     * <p>The TV reports "abc"; typing "d" must send a replacement of 0..3 carrying "abcd". Sending
     * start = end = length made the set append the whole value on every keystroke.
     */
    @Test
    public void aTypedCharacterReplacesTheWholeField() throws Exception {
        serveImeCounters();
        RemoteClient remote = client();
        assertNotNull(remote.connect());
        assertTrue("the session must come up", ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
        Thread.sleep(300);
        remote.typeCharacter("d");
        serverThread.join(6000);
        assertEquals("the replacement must start at 0", 0, editStart.get());
        assertEquals("and end at the length the TV reported", 3, editEnd.get());
        assertEquals("and carry the whole new text", "abcd", editValue.get());
        remote.close();
    }

    /** A text edit must echo the counters the TV reported, not a counter of our own. */
    @Test
    public void aTextEditEchoesTheCountersTheTvReported() throws Exception {
        serveImeCounters();
        RemoteClient remote = client();
        assertNotNull(remote.connect());
        assertTrue("the session must come up", ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
        Thread.sleep(300);
        remote.typeCharacter("a");
        serverThread.join(6000);
        assertEquals("ime_counter must be the TV's", 41, echoedImeCounter.get());
        assertEquals("field_counter must be the TV's", 7, echoedFieldCounter.get());
        remote.close();
    }

    /** A session that never touches a socket. */
    private static class FakeSession implements TvConnection.Session {
        IOException connectFailure;

        @Override
        public void connect() throws IOException {
            if (connectFailure != null) {
                throw connectFailure;
            }
        }

        @Override
        public void sendKey(int keyCode) {
        }

        @Override
        public void sendKey(int keyCode, int direction) {
        }

        @Override
        public void sendText(String text) {
        }

        @Override
        public void typeText(String text) {
        }

        @Override
        public void requestPowerOnBoot() {
        }

        public boolean imeAvailable() {
            return true;
        }

        @Override
        public void close() {
        }
    }

    @Test
    public void aRawSocketMessageNeverReachesTheStatusLine() throws Exception {
        final FakeSession session = new FakeSession();
        session.connectFailure = new SocketException("Socket closed");
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                return session;
            }
        });
        connection.setRetryBackoffMillis(5, 5);
        connection.requestConnect("127.0.0.1");
        long deadline = System.currentTimeMillis() + 3000;
        while (connection.state() != TvConnection.State.FAILED
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        assertEquals(TvConnection.State.FAILED, connection.state());
        String shown = connection.statusText();
        assertEquals("The connection was closed.", shown);
        assertFalse("no raw text on screen: " + shown,
                shown.contains("java.") || shown.contains("Exception") || shown.contains("closed\""));
    }

    @Test
    public void bootingIsWhatTheStatusLineSaysWhileTheSessionIsHeld() throws Exception {
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                return new FakeSession();
            }
        });
        connection.noteBooting();
        assertEquals(TvConnection.State.CONNECTING, connection.state());
        assertEquals("The TV is starting up...", connection.statusText());
    }
}
