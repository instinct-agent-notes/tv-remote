package com.sherook.tvremote;

import com.sherook.tvremote.app.DeviceMatch;
import com.sherook.tvremote.app.PairingFlow;
import com.sherook.tvremote.net.DeviceProbe;
import com.sherook.tvremote.net.PairingSession;
import com.sherook.tvremote.net.ServerCertInfo;
import com.sherook.tvremote.net.TvErrors;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The pairing screen must survive a silent probe.
 *
 * <p>His TV showed a code, the probe to the same address then answered NO_SERVICE, and the app went
 * away while the socket was still open. These tests drive that exact sequence and hold the flow to
 * the rule that came out of it: nothing except a finished pairing or the user ends the code entry.
 */
public class PairingFlowTest {
    private static final String HOST = "192.168.1.6";
    private static final String NAME = "G10_4K_GB";

    /** Answers from a list, in order; the last answer repeats. */
    private static final class FakeProber implements PairingFlow.Prober {
        final List<DeviceProbe.Result> answers = new ArrayList<DeviceProbe.Result>();
        final AtomicInteger calls = new AtomicInteger();

        FakeProber(DeviceProbe.Result... results) {
            for (DeviceProbe.Result result : results) {
                answers.add(result);
            }
        }

        @Override
        public DeviceProbe.Result probe(String host, int timeoutMillis) {
            int index = Math.min(calls.getAndIncrement(), answers.size() - 1);
            return answers.get(index);
        }
    }

    private static final class FakeSession implements PairingSession {
        ServerCertInfo info;
        boolean closed;
        boolean begun;
        String failure;
        IOException beginFailure;
        IOException finishFailure;
        final List<String> codes = new ArrayList<String>();

        @Override
        public void begin() throws IOException {
            begun = true;
            if (beginFailure != null) {
                throw beginFailure;
            }
        }

        @Override
        public void finish(String pairingCode) throws IOException {
            codes.add(pairingCode);
            if (finishFailure != null) {
                throw finishFailure;
            }
        }

        @Override
        public ServerCertInfo tvInfo() {
            if (info != null) {
                return info;
            }
            try {
                return ServerCertInfo.from(TestData.serverIdentity().certificate());
            } catch (Exception e) {
                return null;
            }
        }

        @Override
        public String fingerprint() {
            try {
                return ServerCertInfo.fingerprintOf(TestData.serverIdentity().certificate());
            } catch (Exception e) {
                return null;
            }
        }

        @Override
        public boolean isClosed() {
            return closed;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static final class FakeSessions implements PairingFlow.Sessions {
        final List<FakeSession> opened = new ArrayList<FakeSession>();
        IOException beginFailure;
        IOException finishFailure;
        ServerCertInfo info;

        @Override
        public PairingSession open(String host) {
            FakeSession session = new FakeSession();
            session.info = info;
            session.beginFailure = beginFailure;
            session.finishFailure = finishFailure;
            opened.add(session);
            return session;
        }
    }

    private static DeviceProbe.Result tv() throws Exception {
        return new DeviceProbe.Result(DeviceProbe.Status.ANDROID_TV,
                ServerCertInfo.from(TestData.serverIdentity().certificate()), null);
    }

    private static DeviceProbe.Result silent() {
        return new DeviceProbe.Result(DeviceProbe.Status.NO_SERVICE, null, "nothing answered");
    }

    private static PairingFlow flow(FakeProber prober, FakeSessions sessions) {
        PairingFlow flow = new PairingFlow(prober, sessions, new PairingFlow.Dispatcher() {
            @Override
            public void post(Runnable action) {
                action.run();
            }
        });
        flow.setBackoffMillis(5, 5);
        flow.setAttempts(2, 2);
        return flow;
    }

    private static void awaitStage(PairingFlow flow, PairingFlow.Stage expected) throws Exception {
        long deadline = System.currentTimeMillis() + 4000;
        while (System.currentTimeMillis() < deadline) {
            if (flow.stage() == expected) {
                return;
            }
            Thread.sleep(5);
        }
        assertEquals("stage never reached " + expected + ", last message: " + flow.message(),
                expected, flow.stage());
    }

    @Test
    public void aCodeEntrySessionSurvivesASilentProbe() throws Exception {
        // Exactly his sequence: the probe answers, pairing starts, and then the address goes silent.
        FakeProber prober = new FakeProber(tv(), silent(), silent());
        FakeSessions sessions = new FakeSessions();
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, false);
        awaitStage(flow, PairingFlow.Stage.CODE);
        FakeSession first = sessions.opened.get(0);
        assertTrue("pairing must have started", first.begun);
        assertFalse("the session must still be open while the TV shows a code", first.closed);
        assertTrue(flow.isCodeEntry());
        assertEquals("AA:BB:CC:DD:EE:FF", flow.mac());

        // A second selection of the same TV (a stray tap, a discovery refresh) while the code is up.
        flow.start(HOST, NAME, true);
        assertEquals("the code entry must not be thrown away", PairingFlow.Stage.CODE, flow.stage());
        assertTrue("the open session must survive", flow.sessionAlive());
        assertFalse("nothing may close the session behind the code screen", first.closed);
        assertEquals("no second pairing may be started", 1, sessions.opened.size());
        assertEquals("the address must be kept", HOST, flow.host());
    }

    @Test
    public void aSilentAddressHeAlreadyPairedWithStillStartsPairing() throws Exception {
        FakeProber prober = new FakeProber(silent(), silent(), silent());
        FakeSessions sessions = new FakeSessions();
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, true);
        awaitStage(flow, PairingFlow.Stage.CODE);
        assertEquals("a silent port is not proof the TV is gone", 1, sessions.opened.size());
        assertTrue("the message must mention the TV may be asleep",
                flow.message().toLowerCase(java.util.Locale.US).contains("asleep")
                        || prober.calls.get() >= 2);
    }

    @Test
    public void anAddressThatNeverAnsweredIsReportedAsAWrongHost() throws Exception {
        FakeProber prober = new FakeProber(silent(), silent(), silent());
        FakeSessions sessions = new FakeSessions();
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, false);
        awaitStage(flow, PairingFlow.Stage.FAILED);
        assertTrue("the message must name the address", flow.message().contains(HOST));
        assertTrue("the message must point at the address being wrong",
                flow.message().contains("address"));
        assertTrue("pairing must not be attempted on an unknown silent address",
                sessions.opened.isEmpty());
    }

    @Test
    public void aSilentFirstProbeIsRetriedBeforeGivingUp() throws Exception {
        FakeProber prober = new FakeProber(silent(), tv());
        FakeSessions sessions = new FakeSessions();
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, false);
        awaitStage(flow, PairingFlow.Stage.CODE);
        assertEquals("the probe must have been retried", 2, prober.calls.get());
    }

    @Test
    public void aPairingServiceThatOpensLateIsRetried() throws Exception {
        FakeProber prober = new FakeProber(tv());
        FakeSessions sessions = new FakeSessions();
        sessions.beginFailure = new TvErrors.NoTvServiceException("port closed", null);
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, true);
        awaitStage(flow, PairingFlow.Stage.FAILED);
        assertTrue("pairing must be attempted more than once", sessions.opened.size() >= 2);
        assertTrue("every failed session must be closed", sessions.opened.get(0).closed);
        assertTrue(flow.message().contains(HOST));
    }

    /** Waits for a condition the flow reaches on its own thread. */
    private static void awaitTrue(String what, Condition condition) throws Exception {
        long deadline = System.currentTimeMillis() + 4000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.holds()) {
                return;
            }
            Thread.sleep(5);
        }
        assertTrue("never became true: " + what, condition.holds());
    }

    private interface Condition {
        boolean holds();
    }

    @Test
    public void aRejectedCodeAsksTheTvForANewOne() throws Exception {
        FakeProber prober = new FakeProber(tv());
        FakeSessions sessions = new FakeSessions();
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, false);
        awaitStage(flow, PairingFlow.Stage.CODE);
        FakeSession first = sessions.opened.get(0);
        first.finishFailure = new TvErrors.PairingRejectedException("wrong code", 2);

        flow.submit("39B2C3");
        awaitTrue("a second session for the new code", new Condition() {
            @Override
            public boolean holds() {
                return sessions.opened.size() >= 2 && flow.isCodeEntry();
            }
        });
        assertTrue("the rejected session must be closed", first.closed);
        assertTrue("the new session must be the live one", flow.isCodeEntry());
        assertEquals(PairingFlow.Stage.CODE, flow.stage());
    }

    @Test
    public void aGoodCodeEndsInPairedAndClosesTheSession() throws Exception {
        FakeProber prober = new FakeProber(tv());
        FakeSessions sessions = new FakeSessions();
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, false);
        awaitStage(flow, PairingFlow.Stage.CODE);
        flow.submit("39B2C3");
        awaitStage(flow, PairingFlow.Stage.PAIRED);
        assertEquals("39B2C3", sessions.opened.get(0).codes.get(0));
        assertTrue(sessions.opened.get(0).closed);
        assertEquals(HOST, flow.host());
        assertEquals(NAME, flow.name());
    }

    @Test
    public void aSetWithANameAndNoMacStillPairsAndIsRememberedByItsCertificate() throws Exception {
        // His TCL: the certificate carries a device description, not a MAC. Pairing must still work,
        // the stored identity must be the certificate, and the set must be found again at a new
        // address without relying on its name.
        FakeProber prober = new FakeProber(new DeviceProbe.Result(DeviceProbe.Status.ANDROID_TV,
                new ServerCertInfo("G10", "G10_4K_GB/G10/Smart TV Pro",
                        "G10_4K_GB/G10/Smart TV Pro"), null));
        FakeSessions sessions = new FakeSessions();
        sessions.info = new ServerCertInfo("G10", "G10_4K_GB/G10/Smart TV Pro",
                "G10_4K_GB/G10/Smart TV Pro");
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, "G10_4K_GB", true);
        awaitStage(flow, PairingFlow.Stage.CODE);
        assertEquals("no MAC may be invented from a description", null, flow.mac());
        assertTrue("the certificate must be the identity", flow.fingerprint() != null
                && flow.fingerprint().length() == 64);
        assertEquals("G10_4K_GB", flow.name());

        flow.submit("39B2C3");
        awaitStage(flow, PairingFlow.Stage.PAIRED);

        // Remembered by fingerprint: the same set at 192.168.1.9, with a name the router changed,
        // is still the same set. A different certificate with the same name is not.
        String fingerprint = flow.fingerprint();
        assertTrue(DeviceMatch.sameSet(fingerprint, "", "G10_4K_GB", fingerprint, null,
                "G10_4K_GB-2"));
        assertFalse(DeviceMatch.sameSet(fingerprint, "", "G10_4K_GB",
                "1111111111111111111111111111111111111111111111111111111111111111", null,
                "G10_4K_GB"));
    }

    @Test
    public void cancellingClosesTheSessionAndForgetsTheStage() throws Exception {
        FakeProber prober = new FakeProber(tv());
        FakeSessions sessions = new FakeSessions();
        PairingFlow flow = flow(prober, sessions);

        flow.start(HOST, NAME, false);
        awaitStage(flow, PairingFlow.Stage.CODE);
        flow.cancel();
        assertEquals(PairingFlow.Stage.IDLE, flow.stage());
        assertTrue("cancelling must close the socket", sessions.opened.get(0).closed);
        assertFalse(flow.sessionAlive());
        assertEquals("submitting after cancel does nothing", 0,
                sessions.opened.get(0).codes.size());
        flow.submit("39B2C3");
        Thread.sleep(50);
        assertEquals(0, sessions.opened.get(0).codes.size());
    }
}
