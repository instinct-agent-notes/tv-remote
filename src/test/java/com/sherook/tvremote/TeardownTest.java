package com.sherook.tvremote;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Teardown must never do socket I/O on the thread that owns the views.
 *
 * <p>The crash he hit was a {@code NetworkOnMainThreadException} thrown from
 * {@code ConscryptEngineSocket.close} while {@code PairActivity.onDestroy} closed the pairing socket:
 * closing a TLS socket writes its queued records, and Android refuses that write on the main thread.
 * The fix routes every close through {@code SocketCloser}, and this test keeps it that way by reading
 * the sources. It is a source check on purpose: the real failure only exists on Android, where the
 * JVM tests cannot run.
 */
public class TeardownTest {
    private static final File MAIN = new File("src/main/java/com/sherook/tvremote");

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), Charset.forName("UTF-8"));
    }

    private static List<File> javaFiles(File directory) {
        List<File> files = new ArrayList<File>();
        File[] children = directory.listFiles();
        if (children == null) {
            return files;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                files.addAll(javaFiles(child));
            } else if (child.getName().endsWith(".java")) {
                files.add(child);
            }
        }
        return files;
    }

    @Test
    public void theSourcesAreWhereThisTestThinksTheyAre() {
        assertTrue("run the tests from the project root", MAIN.isDirectory());
    }

    @Test
    public void noScreenTouchesASocketOrItsStreams() throws Exception {
        File ui = new File(MAIN, "ui");
        List<File> files = javaFiles(ui);
        assertFalse("the ui package should exist", files.isEmpty());
        // A screen may read LinkProperties (that is data, not I/O) but never own a socket or a
        // stream: those belong to the net package, which hands teardown to SocketCloser.
        String[] forbidden = {"SSLSocket", "java.net.Socket", "getOutputStream()", "getInputStream()",
                "HttpURLConnection", "new Socket("};
        for (File file : files) {
            String source = read(file);
            for (String token : forbidden) {
                if (source.contains(token)) {
                    fail(file.getName() + " must not touch sockets or streams directly: found '"
                            + token + "'");
                }
            }
        }
    }

    @Test
    public void everyCloseGoesThroughTheBackgroundCloser() throws Exception {
        String[] closers = {"net/PairingClient.java", "net/RemoteClient.java", "net/DeviceProbe.java"};
        for (String name : closers) {
            String source = read(new File(MAIN, name));
            assertTrue(name + " must hand its socket to SocketCloser",
                    source.contains("SocketCloser.closeQuietly"));
            assertFalse(name + " must not close a socket in place", source.contains("socket.close()"));
        }
    }

    @Test
    public void theCloserRunsOnItsOwnThread() throws Exception {
        String source = read(new File(MAIN, "net/SocketCloser.java"));
        assertTrue(source.contains("setDaemon(true)"));
        assertTrue("closing must never block the caller", source.contains("CLOSER.execute"));
    }

    @Test
    public void pairingTeardownIsGuardedAgainstBeingCalledTwice() throws Exception {
        String source = read(new File(MAIN, "net/PairingClient.java"));
        assertTrue("close() must be idempotent", source.contains("synchronized (this)"));
        assertTrue("close() must not leave a live socket behind", source.contains("socket = null"));
    }
}
