package com.sherook.tvremote;

import com.sherook.tvremote.app.TvConnection;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The status line and the button path must always agree.
 *
 * <p>For every state this asserts both halves at once: what the status line would show, and what a
 * key press returns. A build that can say "Connected" while a press answers "not connected" fails
 * here.
 */
public class TvConnectionTest {
    /** A session that never touches a socket. */
    private static final class FakeSession implements TvConnection.Session {
        final List<Integer> sent = new ArrayList<Integer>();
        final List<String> texts = new ArrayList<String>();
        final CountDownLatch release = new CountDownLatch(1);
        final boolean blockOnConnect;
        boolean open = true;
        IOException sendFailure;
        IOException connectFailure;

        FakeSession(boolean blockOnConnect) {
            this.blockOnConnect = blockOnConnect;
        }

        @Override
        public void connect() throws IOException {
            if (connectFailure != null) {
                throw connectFailure;
            }
            if (blockOnConnect) {
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }

        @Override
        public void sendKey(int keyCode) throws IOException {
            if (sendFailure != null) {
                throw sendFailure;
            }
            sent.add(keyCode);
        }

        @Override
        public void sendKey(int keyCode, int direction) throws IOException {
            sent.add(keyCode);
        }

        @Override
        public void sendText(String text) throws IOException {
            if (sendFailure != null) {
                throw sendFailure;
            }
            texts.add(text);
        }

        @Override
        public boolean imeAvailable() {
            return true;
        }

        @Override
        public void close() {
            open = false;
        }
    }

    private static TvConnection connectionWith(final TvConnection.Session session) {
        return new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                return session;
            }
        });
    }

    private static void awaitState(TvConnection connection, TvConnection.State expected) throws Exception {
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            if (connection.state() == expected) {
                return;
            }
            Thread.sleep(10);
        }
        assertEquals("state never reached " + expected, expected, connection.state());
    }

    @Test
    public void noSessionMeansNoCommands() {
        TvConnection connection = connectionWith(null);
        assertEquals(TvConnection.State.NONE, connection.state());
        assertEquals("Not connected", connection.statusText());
        assertEquals(TvConnection.SendResult.NOT_CONNECTED, connection.send(19));
        assertTrue("status and send must agree",
                connection.state() != TvConnection.State.READY);
    }

    @Test
    public void connectingReportsConnectingAndRefusesQuietly() throws Exception {
        FakeSession session = new FakeSession(true);
        TvConnection connection = connectionWith(session);
        connection.connect("127.0.0.1");
        awaitState(connection, TvConnection.State.CONNECTING);
        assertEquals("Connecting...", connection.statusText());
        assertEquals(TvConnection.SendResult.CONNECTING, connection.send(19));
        assertTrue("nothing may be sent before the handshake", session.sent.isEmpty());
        session.release.countDown();
    }

    @Test
    public void readySendsAndSaysConnected() throws Exception {
        FakeSession session = new FakeSession(false);
        TvConnection connection = connectionWith(session);
        connection.connect("127.0.0.1");
        // The adapter calls markReady when the TV finishes the handshake.
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline && connection.state() != TvConnection.State.CONNECTING) {
            Thread.sleep(5);
        }
        connection.markReady();
        awaitState(connection, TvConnection.State.READY);
        assertEquals("Connected", connection.statusText());
        assertEquals(TvConnection.SendResult.SENT, connection.send(20));
        assertEquals(1, session.sent.size());
        assertEquals(Integer.valueOf(20), session.sent.get(0));
    }

    @Test
    public void failedHandshakeIsRetriedOnceWithAFreshSession() throws Exception {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession fresh = new FakeSession(false);
                if (opened.isEmpty()) {
                    fresh.connectFailure = new IOException("closed the connection during setup");
                }
                opened.add(fresh);
                return fresh;
            }
        });
        connection.connect("127.0.0.1");
        awaitState(connection, TvConnection.State.READY);
        assertEquals("the failed session plus one fresh retry", 2, opened.size());
        assertTrue("the failed session must be closed", !opened.get(0).open);
        assertEquals(TvConnection.SendResult.SENT, connection.send(19));
        assertEquals(1, opened.get(1).sent.size());
    }

    @Test
    public void repeatedFailuresStopAndNameTheTvServiceFix() throws Exception {
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession broken = new FakeSession(false);
                broken.connectFailure = new IOException("closed the connection during setup");
                return broken;
            }
        });
        connection.setRetryBackoffMillis(5, 5, 5);
        connection.connect("127.0.0.1");
        awaitState(connection, TvConnection.State.FAILED);
        String text = connection.statusText();
        assertTrue("the message must name the fix, got: " + text, text.contains("Clear data"));
        assertEquals(TvConnection.SendResult.NOT_CONNECTED, connection.send(19));
    }

    @Test
    public void losingTheSessionStopsSendingAndSaysSo() throws Exception {
        FakeSession session = new FakeSession(false);
        TvConnection connection = connectionWith(session);
        connection.connect("127.0.0.1");
        connection.markReady();
        awaitState(connection, TvConnection.State.READY);
        connection.markLost("The connection to the TV was lost");
        awaitState(connection, TvConnection.State.NONE);
        assertEquals("The connection to the TV was lost", connection.statusText());
        assertEquals(TvConnection.SendResult.NOT_CONNECTED, connection.send(20));
    }

    @Test
    public void aFailedWriteIsNotReportedAsSent() throws Exception {
        FakeSession session = new FakeSession(false);
        TvConnection connection = connectionWith(session);
        connection.connect("127.0.0.1");
        connection.markReady();
        awaitState(connection, TvConnection.State.READY);
        session.sendFailure = new IOException("socket gone");
        assertEquals(TvConnection.SendResult.NOT_CONNECTED, connection.send(20));
        assertEquals(TvConnection.State.NONE, connection.state());
    }

    @Test
    public void statusAndSendAgreeInEveryState() throws Exception {
        TvConnection none = connectionWith(null);
        assertEquals(none.state() == TvConnection.State.READY,
                none.send(19) == TvConnection.SendResult.SENT);

        FakeSession session = new FakeSession(false);
        TvConnection ready = connectionWith(session);
        ready.connect("127.0.0.1");
        ready.markReady();
        awaitState(ready, TvConnection.State.READY);
        assertEquals(ready.state() == TvConnection.State.READY,
                ready.send(19) == TvConnection.SendResult.SENT);
        assertEquals("Connected", ready.statusText());
    }
}
