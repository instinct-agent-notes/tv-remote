package com.sherook.tvremote;

import com.sherook.tvremote.app.TypeQueue;

import org.junit.Test;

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
}
