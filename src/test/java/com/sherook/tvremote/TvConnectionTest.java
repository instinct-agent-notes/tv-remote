package com.sherook.tvremote;

import com.sherook.tvremote.app.TvConnection;
import com.sherook.tvremote.net.TvErrors;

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
    private static class FakeSession implements TvConnection.Session {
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
        public void typeText(String text) throws IOException {
            texts.add(text);
        }

        @Override
        public void sendText(String text) throws IOException {
            if (sendFailure != null) {
                throw sendFailure;
            }
            texts.add(text);
        }

        @Override
        public void requestPowerOnBoot() {
        }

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

    /** Only the TV saying started=false is evidence the set is off. */
    @Test
    public void onlyAStartedFalseReportCountsAsEvidenceTheSetIsOff() throws Exception {
        FakeSession session = new FakeSession(true);
        TvConnection connection = connectionWith(session);
        connection.setRetryBackoffMillis(5, 5);
        assertTrue("a fresh connection knows nothing", !connection.evidenceTvIsOff());
        connection.requestConnect("127.0.0.1");
        awaitState(connection, TvConnection.State.CONNECTING);
        assertTrue("being mid-attempt is not evidence of anything", !connection.evidenceTvIsOff());
        connection.noteBooting();
        assertTrue("the TV said started=false: now the app knows", connection.evidenceTvIsOff());
        session.release.countDown();
        awaitState(connection, TvConnection.State.READY);
        connection.markReady(session);
        assertTrue("once the set is up, that evidence is gone", !connection.evidenceTvIsOff());
    }

    /** A replaced session's late goodbye must not touch the session that replaced it. */
    @Test
    public void aStaleSessionCannotTearDownTheLiveOne() throws Exception {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession session = new FakeSession(false);
                opened.add(session);
                return session;
            }
        });
        connection.setRetryBackoffMillis(5, 5);
        connection.requestConnect("127.0.0.1");
        awaitState(connection, TvConnection.State.READY);
        FakeSession first = opened.get(0);
        // A second connect replaces the session, exactly as a host refresh or a resume does.
        connection.connect("127.0.0.1");
        long deadline = System.currentTimeMillis() + 3000;
        while (opened.size() < 2 && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        assertEquals("the second session must have been opened", 2, opened.size());
        FakeSession second = opened.get(1);
        awaitState(connection, TvConnection.State.READY);
        // The first session's reader now reports that it ended.
        connection.markLost(first, "The connection to the TV was lost");
        Thread.sleep(50);
        assertTrue("the live session must stay open", second.open);
        assertEquals("the live session must stay ready", TvConnection.State.READY, connection.state());
        assertEquals("and must still take key presses", TvConnection.SendResult.SENT,
                connection.send(1));
    }

    @Test
    public void aReadySessionIsNeverReplacedByARequestConnect() throws Exception {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession session = new FakeSession(false);
                opened.add(session);
                return session;
            }
        });
        connection.setRetryBackoffMillis(5, 5);
        connection.requestConnect("127.0.0.1");
        awaitState(connection, TvConnection.State.READY);
        connection.requestConnect("127.0.0.1");
        Thread.sleep(100);
        assertEquals("the live session must not be closed and replaced", 1, opened.size());
        assertTrue("the live session must still be open", opened.get(0).open);
        assertEquals(TvConnection.State.READY, connection.state());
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
        connection.markReady(null);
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
        connection.markReady(null);
        awaitState(connection, TvConnection.State.READY);
        connection.markLost(null, "The connection to the TV was lost");
        awaitState(connection, TvConnection.State.NONE);
        assertEquals("The connection to the TV was lost", connection.statusText());
        assertEquals(TvConnection.SendResult.NOT_CONNECTED, connection.send(20));
    }

    @Test
    public void aFailedWriteIsNotReportedAsSent() throws Exception {
        FakeSession session = new FakeSession(false);
        TvConnection connection = connectionWith(session);
        connection.connect("127.0.0.1");
        connection.markReady(null);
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
        ready.markReady(null);
        awaitState(ready, TvConnection.State.READY);
        assertEquals(ready.state() == TvConnection.State.READY,
                ready.send(19) == TvConnection.SendResult.SENT);
        assertEquals("Connected", ready.statusText());
    }

    @Test
    public void onlyOneSessionIsEverOpen() throws Exception {
        // His log had two sessions connecting a second apart while a third retried.
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession session = new FakeSession(false) {
                    @Override
                    public void connect() throws IOException {
                        try {
                            Thread.sleep(150);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                };
                opened.add(session);
                return session;
            }
        });
        connection.connect("192.168.1.6");
        connection.connect("192.168.1.6");
        connection.connect("192.168.1.6");
        awaitState(connection, TvConnection.State.READY);
        int open = 0;
        for (FakeSession session : opened) {
            if (session.open) {
                open++;
            }
        }
        assertEquals("every earlier session must be closed before a new one opens", 1, open);
    }

    @Test
    public void aTvThatSaysItIsGoingOffIsNotRetried() throws Exception {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession session = new FakeSession(false);
                opened.add(session);
                return session;
            }
        });
        connection.setRetryBackoffMillis(5, 5, 5);
        connection.connect("192.168.1.6");
        awaitState(connection, TvConnection.State.READY);
        connection.stopForPowerOff("The TV is off");
        assertEquals("The TV is off", connection.statusText());
        Thread.sleep(150);
        assertEquals("a set that said it is off must not be retried", 1, opened.size());
        assertEquals(TvConnection.State.NONE, connection.state());
    }

    @Test
    public void aPausedConnectionStopsRetrying() throws Exception {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession session = new FakeSession(false);
                session.connectFailure = new TvErrors.NoTvServiceException("off", null);
                opened.add(session);
                return session;
            }
        });
        connection.setRetryBackoffMillis(300, 300, 300);
        connection.connect("192.168.1.6");
        Thread.sleep(80);
        connection.pause();
        int afterPause = opened.size();
        Thread.sleep(500);
        assertEquals("a backgrounded app must not keep retrying", afterPause, opened.size());
    }

    @Test
    public void theBackoffGrowsAndIsCapped() throws Exception {
        // The waits themselves: a second, doubling to a thirty-second cap, seven attempts.
        long[] expected = {1000L, 2000L, 4000L, 8000L, 15000L, 30000L};
        java.lang.reflect.Field field = TvConnection.class.getDeclaredField("BACKOFF_MS");
        field.setAccessible(true);
        long[] actual = (long[]) field.get(null);
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals("wait " + i, expected[i], actual[i]);
        }
        for (int i = 1; i < actual.length; i++) {
            assertTrue("each wait must be longer than the one before", actual[i] > actual[i - 1]);
        }
        assertTrue("the cap must stay at half a minute", actual[actual.length - 1] <= 30000L);
    }

    @Test
    public void aSilentTvSaysItMayBeAsleep() throws Exception {
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession silent = new FakeSession(false);
                silent.connectFailure = new TvErrors.NoTvServiceException(
                        "Nothing answered on port 6466 at 192.168.1.6", null);
                return silent;
            }
        });
        connection.setRetryBackoffMillis(5, 5, 5);
        connection.connect("192.168.1.6");
        awaitState(connection, TvConnection.State.FAILED);
        String text = connection.statusText();
        assertTrue("the message must name the address, got: " + text, text.contains("192.168.1.6"));
        assertTrue("the message must say the TV may be asleep, got: " + text,
                text.contains("asleep"));
    }

    @Test
    public void aSilentTvIsRetriedBeforeGivingUp() throws Exception {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession session = new FakeSession(false);
                if (opened.size() < 2) {
                    session.connectFailure = new TvErrors.NoTvServiceException("asleep", null);
                }
                opened.add(session);
                return session;
            }
        });
        connection.setRetryBackoffMillis(5, 5, 5);
        connection.connect("192.168.1.6");
        awaitState(connection, TvConnection.State.READY);
        assertEquals("two silent attempts plus the one that worked", 3, opened.size());
    }

    @Test
    public void oneSupervisorMeansOneLoopAndOneAttemptSequence() throws Exception {
        // Three observers asked for a connection at once and the app ran three loops, each starting
        // its own backoff at attempt one, so a switched-off TV was hit every few seconds.
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        final List<String> attempts = new ArrayList<String>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                FakeSession session = new FakeSession(false);
                session.connectFailure = new TvErrors.NoTvServiceException("off", null);
                opened.add(session);
                attempts.add(host);
                return session;
            }
        });
        connection.setRetryBackoffMillis(60, 60, 60);
        connection.requestConnect("192.168.1.6");
        connection.requestConnect("192.168.1.6");
        connection.requestConnect("192.168.1.6");
        Thread.sleep(40);
        assertEquals("only one loop may be running", 1, opened.size());
        assertTrue(connection.isWorking());
        // The single loop walks its own schedule: attempt 2, 3, 4 - not three fresh attempt 1s.
        Thread.sleep(260);
        assertEquals("one attempt sequence, not three", 4, opened.size());
    }

    @Test
    public void aPowerOffStopBlocksAutomaticReconnects() throws Exception {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                opened.add(new FakeSession(false));
                return new FakeSession(false);
            }
        });
        connection.connect("192.168.1.6");
        connection.stopForPowerOff("The TV is off");
        connection.requestConnect("192.168.1.6");
        connection.requestConnect("192.168.1.6");
        Thread.sleep(80);
        assertEquals("nothing may connect while the TV is known to be off", 1, opened.size());
        connection.connect("192.168.1.6");
        Thread.sleep(80);
        assertEquals("the user asking again does connect", 2, opened.size());
    }
}
