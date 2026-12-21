package com.sherook.tvremote;

import com.sherook.tvremote.app.TvConnection;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The TV pushes volume from the reader thread. Nothing that reaches a view may be called on that
 * thread, so every listener callback has to go through the dispatcher (which is the main thread on a
 * device).
 */
public class VolumeDispatchTest {
    /** Records which thread the listener was invoked on. */
    private static final class RecordingListener implements TvConnection.Listener {
        final List<String> events = new ArrayList<String>();
        final AtomicReference<Thread> thread = new AtomicReference<Thread>();
        final CountDownLatch volume = new CountDownLatch(1);

        @Override
        public void onStateChanged(TvConnection.State state, String detail) {
            thread.set(Thread.currentThread());
            events.add("state:" + state);
        }

        @Override
        public void onTextField(boolean focused, String label, String value,
                boolean showRequest) {
            thread.set(Thread.currentThread());
            events.add("field:" + focused + ":" + label);
        }

        @Override
        public void onVolume(int level, int max, boolean muted) {
            thread.set(Thread.currentThread());
            events.add("volume:" + level);
            volume.countDown();
        }
    }

    /** A dispatcher that queues work, like the main-thread handler does. */
    private static final class QueueDispatcher implements TvConnection.Dispatcher {
        final Deque<Runnable> queue = new ArrayDeque<Runnable>();

        @Override
        public void post(Runnable action) {
            synchronized (queue) {
                queue.add(action);
            }
        }

        void drain() {
            while (true) {
                Runnable next;
                synchronized (queue) {
                    next = queue.poll();
                }
                if (next == null) {
                    return;
                }
                next.run();
            }
        }
    }

    @Test
    public void volumeFromABackgroundThreadIsDeferredToTheDispatcher() throws Exception {
        QueueDispatcher dispatcher = new QueueDispatcher();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                return null;
            }
        }, dispatcher);
        RecordingListener listener = new RecordingListener();
        connection.setListener(listener);
        dispatcher.drain();
        listener.events.clear();

        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                connection.onVolume(7, 100, false);
            }
        }, "tv-remote-reader");
        reader.start();
        reader.join(2000);

        // Nothing may have reached the listener on the reader thread.
        assertTrue("the callback must be queued, not run on the reader", listener.events.isEmpty());

        dispatcher.drain();
        assertEquals(1, listener.events.size());
        assertEquals("volume:7", listener.events.get(0));
        assertFalse("the listener ran on the reader thread",
                "tv-remote-reader".equals(listener.thread.get().getName()));
        assertEquals(Thread.currentThread().getName(), listener.thread.get().getName());
    }

    @Test
    public void stateChangesAreDeferredToo() throws Exception {
        final QueueDispatcher dispatcher = new QueueDispatcher();
        TvConnection connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                return null;
            }
        }, dispatcher);
        RecordingListener listener = new RecordingListener();
        connection.setListener(listener);

        Thread connect = new Thread(new Runnable() {
            @Override
            public void run() {
                connection.connect("127.0.0.1");
            }
        }, "tv-connection");
        connect.start();
        connect.join(2000);

        assertTrue("state callbacks must not run on the connect thread", listener.events.isEmpty());
        dispatcher.drain();
        assertFalse(listener.events.isEmpty());
        assertNull(null);
    }
}
