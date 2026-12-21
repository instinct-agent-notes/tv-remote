package com.sherook.tvremote;

import com.sherook.tvremote.app.TypeQueue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Typing reaches the TV as it happens; only a busy socket may merge characters. */
public class TypeQueueTest {
    @Test
    public void everyCharacterGoesOutImmediately() {
        TypeQueue queue = new TypeQueue();
        assertEquals("h", queue.enqueue("h"));
        assertNull("busy while h is on its way", queue.enqueue("e"));
        assertEquals("e", queue.sent());
        assertNull(queue.sent());
        assertEquals("l", queue.enqueue("l"));
    }

    @Test
    public void charactersTypedWhileTheSocketIsBusyAreMergedNotDropped() {
        TypeQueue queue = new TypeQueue();
        assertEquals("a", queue.enqueue("a"));
        assertNull("busy: this must wait", queue.enqueue("b"));
        assertNull(queue.enqueue("c"));
        assertEquals("bc", queue.sent());
        assertNull(queue.sent());
        assertTrue(queue.isEmpty());
    }

    @Test
    public void enterFlushesWhatIsStillOwed() {
        TypeQueue queue = new TypeQueue();
        assertEquals("a", queue.enqueue("a"));
        queue.enqueue("b");
        queue.enqueue("c");
        assertEquals("bc", queue.flush());
        assertNull("nothing left after the flush", queue.flush());
        assertNull("the flushed text is still on its way", queue.enqueue("d"));
        assertEquals("d goes out when the flush finishes", "d", queue.sent());
        assertNull(queue.sent());
        assertEquals("the socket is free again", "e", queue.enqueue("e"));
    }

    /** One failed send used to leave the queue in flight forever, swallowing every later character. */
    @Test
    public void aFailedSendDoesNotLeaveTheQueueStuck() {
        TypeQueue queue = new TypeQueue();
        assertEquals("a", queue.enqueue("a"));
        queue.failed();
        assertEquals("the next character goes out after a failure", "b", queue.enqueue("b"));
        queue.failed();
        assertEquals("and again", "c", queue.enqueue("c"));
    }

    /** Text that piled up during a failure is still owed, not thrown away. */
    @Test
    public void textOwedDuringAFailedSendIsSentWithTheNextCharacter() {
        TypeQueue queue = new TypeQueue();
        assertEquals("a", queue.enqueue("a"));
        assertNull(queue.enqueue("b"));
        queue.failed();
        // "a" was already handed out; "b" waited, and goes out with "c".
        assertEquals("bc goes out together", "bc", queue.enqueue("c"));
    }

    /** Characters arrive on the UI thread and results on the typing thread. */
    @Test
    public void concurrentEnqueuesLoseNothing() throws Exception {
        final TypeQueue queue = new TypeQueue();
        final int threads = 4;
        final int perThread = 200;
        final List<String> handedOut = Collections.synchronizedList(new ArrayList<String>());
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            final char letter = (char) ('a' + t);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        start.await();
                        for (int i = 0; i < perThread; i++) {
                            String now = queue.enqueue(String.valueOf(letter));
                            if (now != null) {
                                handedOut.add(now);
                                // Drain like the send thread does, so the queue keeps moving.
                                String next = queue.sent();
                                while (next != null) {
                                    handedOut.add(next);
                                    next = queue.sent();
                                }
                            }
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                }
            }).start();
        }
        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        String owed = queue.flush();
        if (owed != null) {
            handedOut.add(owed);
        }
        StringBuilder all = new StringBuilder();
        for (String piece : handedOut) {
            all.append(piece);
        }
        assertEquals("every character must reach the TV exactly once",
                threads * perThread, all.length());
        for (int t = 0; t < threads; t++) {
            char letter = (char) ('a' + t);
            int seen = 0;
            for (int i = 0; i < all.length(); i++) {
                if (all.charAt(i) == letter) {
                    seen++;
                }
            }
            assertEquals("no character of " + letter + " may be lost or duplicated",
                    perThread, seen);
        }
    }
}
