package com.sherook.tvremote.net;

import java.io.Closeable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Closes sockets somewhere other than the calling thread.
 *
 * <p>Closing a socket is not free of I/O: a TLS socket with queued records writes them out while it
 * shuts down, and Android throws {@link android.os.NetworkOnMainThreadException} from that write.
 * That is how the app crashed while leaving the pairing screen, with the stack ending in
 * {@code ConscryptEngineSocket.close}. Every teardown path therefore hands the socket to this class
 * instead of closing it in place, so a close from the UI thread never touches the network and never
 * blocks.
 */
public final class SocketCloser {
    private static final ExecutorService CLOSER = Executors.newCachedThreadPool(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "socket-close");
            thread.setDaemon(true);
            return thread;
        }
    });

    private SocketCloser() {
    }

    /** Closes the socket on a background thread. Never throws, never blocks the caller. */
    public static void closeQuietly(final Closeable closeable) {
        if (closeable == null) {
            return;
        }
        Runnable task = new Runnable() {
            @Override
            public void run() {
                try {
                    closeable.close();
                } catch (Throwable ignored) {
                    // nothing left to do with it
                }
            }
        };
        try {
            CLOSER.execute(task);
        } catch (Throwable rejected) {
            // The pool is gone (shutdown, or a runtime without executors): one daemon thread is
            // still better than closing on the caller's thread.
            Thread thread = new Thread(task, "socket-close");
            thread.setDaemon(true);
            try {
                thread.start();
            } catch (Throwable ignored) {
                // nowhere left to run it; the socket dies with the process
            }
        }
    }
}
