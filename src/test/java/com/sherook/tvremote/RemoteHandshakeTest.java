package com.sherook.tvremote;

import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.RemoteClient;
import com.sherook.tvremote.proto.KeyCodes;
import com.sherook.tvremote.proto.Proto;
import com.sherook.tvremote.proto.RemoteMessages;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Exercises the remote session (port 6466) against a mock TV on loopback: feature handshake, key
 * injection, ping/pong and volume reporting.
 */
public class RemoteHandshakeTest {
    /** What the mock TV offers: the bits a TCL B7K advertises, IME included. */
    private static final int TV_FEATURES = RemoteMessages.FEATURE_PING | RemoteMessages.FEATURE_KEY
            | RemoteMessages.FEATURE_POWER | RemoteMessages.FEATURE_VOLUME
            | RemoteMessages.FEATURE_APP_LINK | RemoteMessages.FEATURE_IME;
    private SSLServerSocket serverSocket;
    private Thread serverThread;
    private final AtomicReference<Throwable> serverFailure = new AtomicReference<Throwable>();
    private final List<Integer> keysSeen = Collections.synchronizedList(new ArrayList<Integer>());
    private final CountDownLatch handshakeDone = new CountDownLatch(1);
    private final CountDownLatch pingAnswered = new CountDownLatch(1);
    private final CountDownLatch volumeSent = new CountDownLatch(1);
    private final CountDownLatch volumeDelivered = new CountDownLatch(1);
    private volatile int configureSeen = -1;
    private volatile int setActiveSeen = -1;
    private volatile int pingValueSeen = -1;
    private volatile int volumeLevel = -1;
    private volatile int volumeMax = -1;
    private volatile boolean volumeMuted = true;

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
            serverThread.join(5000);
        }
        if (serverFailure.get() != null) {
            throw new AssertionError("mock TV failed", serverFailure.get());
        }
    }

    private void serve() {
        serverThread = new Thread(() -> {
            try {
                SSLSocket socket = (SSLSocket) serverSocket.accept();
                socket.setSoTimeout(15000);
                InputStream in = socket.getInputStream();
                OutputStream out = socket.getOutputStream();

                int tvFeatures = TV_FEATURES;
                Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                        RemoteMessages.F_CONFIGURE,
                        Proto.build(configure -> {
                            Proto.writeInt(configure, 1, tvFeatures);
                            Proto.writeMessage(configure, 2, Proto.build(info -> {
                                Proto.writeString(info, 1, "B7K");
                                Proto.writeString(info, 2, "TCL");
                                Proto.writeString(info, 6, "7.0.1");
                            }));
                        }))));

                RemoteMessages.Parsed clientConfigure = RemoteMessages.parse(Proto.readDelimited(in));
                assertEquals(RemoteMessages.F_CONFIGURE, clientConfigure.field);
                configureSeen = clientConfigure.supportedFeatures;

                // The service sends SetActive itself once the features are prepared; only then does
                // the phone answer with its own SetActive.
                Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                        RemoteMessages.F_SET_ACTIVE,
                        Proto.build(active -> Proto.writeInt(active, 1, tvFeatures)))));

                RemoteMessages.Parsed setActive = RemoteMessages.parse(Proto.readDelimited(in));
                assertEquals(RemoteMessages.F_SET_ACTIVE, setActive.field);
                setActiveSeen = setActive.activeFeatures;

                Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                        RemoteMessages.F_START,
                        Proto.build(start -> Proto.writeBool(start, 1, true)))));
                handshakeDone.countDown();

                while (keysSeen.size() < 6) {
                    byte[] frame = Proto.readDelimited(in);
                    RemoteMessages.Parsed message = RemoteMessages.parse(frame);
                    if (message.field == RemoteMessages.F_KEY_INJECT) {
                        keysSeen.add(message.keyCode);
                    }
                }

                Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                        RemoteMessages.F_PING_REQUEST,
                        Proto.build(ping -> {
                            Proto.writeInt(ping, 1, 42);
                            Proto.writeInt(ping, 2, 1);
                        }))));

                while (pingAnswered.getCount() > 0) {
                    byte[] frame = Proto.readDelimited(in);
                    RemoteMessages.Parsed message = RemoteMessages.parse(frame);
                    if (message.field == RemoteMessages.F_PING_RESPONSE) {
                        pingValueSeen = message.pingValue;
                        pingAnswered.countDown();
                    }
                }

                Proto.writeDelimited(out, Proto.build(frame -> Proto.writeMessage(frame,
                        RemoteMessages.F_SET_VOLUME_LEVEL,
                        Proto.build(volume -> {
                            Proto.writeInt(volume, 6, 100);
                            Proto.writeInt(volume, 7, 24);
                            Proto.writeBool(volume, 8, false);
                        }))));
                volumeSent.countDown();
                volumeDelivered.await(5, TimeUnit.SECONDS);
                Thread.sleep(100);
                socket.close();
            } catch (Throwable t) {
                serverFailure.set(t);
            }
        }, "mock-tv-remote");
        serverThread.start();
    }

    @Test
    public void handshakeKeysPingAndVolume() throws Exception {
        com.sherook.tvremote.net.ProtoLog.setSink(new com.sherook.tvremote.net.ProtoLog.Sink() {
            @Override
            public void add(String message) {
                System.out.println("PROTO " + message);
            }
        });
        serve();
        RemoteClient remote = new RemoteClient("127.0.0.1", TestData.clientIdentity(),
                new RemoteClient.Listener() {
                    @Override
                    public void onReady(RemoteClient.DeviceInfo device) {
                    }

                    @Override
                    public void onVolume(int level, int max, boolean muted) {
                        volumeLevel = level;
                        volumeMax = max;
                        volumeMuted = muted;
                        volumeDelivered.countDown();
                    }

                    @Override
                    public void onPower(boolean on) {
                    }

                    @Override
                    public void onBooting() {
                    }

                    @Override
                    public void onDisconnected(Throwable cause) {
                    }
                });
        remote.setPortOverride(serverSocket.getLocalPort());
        RemoteClient.DeviceInfo info = remote.connect();
        assertNotNull("handshake must report the device", info);
        assertEquals("TCL", info.vendor);
        assertEquals("B7K", info.model);
        assertEquals("7.0.1", info.swVersion);
        assertTrue(handshakeDone.await(5, TimeUnit.SECONDS));

        int[] presses = {KeyCodes.DPAD_UP, KeyCodes.DPAD_DOWN, KeyCodes.DPAD_LEFT,
                KeyCodes.DPAD_RIGHT, KeyCodes.DPAD_CENTER, KeyCodes.BACK};
        for (int press : presses) {
            remote.sendKey(press);
        }

        long deadline = System.currentTimeMillis() + 5000;
        while (keysSeen.size() < presses.length && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertEquals(presses.length, keysSeen.size());
        for (int i = 0; i < presses.length; i++) {
            assertEquals("key " + i, Integer.valueOf(presses[i]), keysSeen.get(i));
        }

        assertTrue("the client must answer pings", pingAnswered.await(5, TimeUnit.SECONDS));
        assertEquals(42, pingValueSeen);

        assertTrue(volumeSent.await(5, TimeUnit.SECONDS));
        assertTrue("volume state must reach the listener", volumeDelivered.await(5, TimeUnit.SECONDS));
        assertEquals(24, volumeLevel);
        assertEquals(100, volumeMax);
        assertEquals(false, volumeMuted);

        // 1.2.0 asks for the text channel too, so the ask is the whole offered set.
        assertEquals(TV_FEATURES, configureSeen);
        assertEquals(TV_FEATURES, setActiveSeen);
        remote.close();
    }
}
