package com.sherook.tvremote.app;

import android.os.Handler;
import android.os.Looper;

import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.RemoteClient;
import com.sherook.tvremote.net.TvErrors;

import java.io.IOException;

/**
 * Owns the remote connection on a background thread and reports state to the UI thread.
 *
 * <p>Everything the protocol layer does is blocking, so the UI never touches a socket directly.
 */
public final class RemoteSession {
    public interface Listener {
        void onConnected(String deviceName);

        void onDisconnected(String reason);

        void onVolume(int level, int max, boolean muted);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final Identity identity;

    private volatile RemoteClient client;
    private volatile boolean stopped;
    /** True once the TV has finished the handshake. Everything else reads this one flag. */
    private volatile boolean ready;
    private volatile boolean announced;

    public RemoteSession(Identity identity, Listener listener) {
        this.identity = identity;
        this.listener = listener;
        ActiveSession.set(this);
    }

    /** Sends a key with an explicit direction; used by the diagnostics test. */
    public void sendTestKey(int keyCode, int direction) {
        RemoteClient session = client;
        if (session == null) {
            return;
        }
        try {
            session.sendKeyWithDirection(keyCode, direction);
        } catch (IOException e) {
            CrashLog.log("test key failed: " + e);
        }
    }

    public void connect(final String host) {
        stopped = false;
        ready = false;
        announced = false;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    CrashLog.log("session connecting to " + host);
                    RemoteClient session = new RemoteClient(host, identity, new RemoteClient.Listener() {
                        @Override
                        public void onReady(RemoteClient.DeviceInfo device) {
                            ready = true;
                            postConnected(device.displayName());
                        }

                        @Override
                        public void onVolume(final int level, final int max, final boolean muted) {
                            main.post(new Runnable() {
                                @Override
                                public void run() {
                                    listener.onVolume(level, max, muted);
                                }
                            });
                        }

                        @Override
                        public void onPower(boolean on) {
                        }

                        @Override
                        public void onBooting() {
                        }

                        @Override
                        public void onDisconnected(final Throwable cause) {
                            if (!stopped) {
                                postDisconnected(describe(cause));
                            }
                        }
                    });
                    // Publish the session before connecting so a key press during the handshake
                    // waits on the same object the status line reports.
                    client = session;
                    session.connect();
                    ready = true;
                    postConnected(session.deviceInfo() == null ? "Android TV"
                            : session.deviceInfo().displayName());
                } catch (final IOException e) {
                    CrashLog.log("session failed: " + e);
                    postDisconnected(describe(e));
                } catch (Throwable t) {
                    CrashLog.log("session crashed: " + t);
                    postDisconnected("Could not connect: " + t);
                }
            }
        }, "tv-connect").start();
    }

    private String describe(Throwable cause) {
        if (cause instanceof TvErrors.NoTvServiceException) {
            return "The TV is not reachable. Check that it is on and on the same Wi-Fi.";
        }
        if (cause instanceof TvErrors.NotAndroidTvException) {
            return "That device is not answering as an Android TV. It may need pairing again.";
        }
        if (cause == null) {
            return "Disconnected";
        }
        String message = cause.getMessage();
        return message == null ? cause.getClass().getSimpleName() : message;
    }

    private void postConnected(final String name) {
        if (announced) {
            return;
        }
        announced = true;
        CrashLog.log("session ready: " + name);
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!stopped) {
                    listener.onConnected(name);
                }
            }
        });
    }

    private void postDisconnected(final String reason) {
        ready = false;
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!stopped) {
                    listener.onDisconnected(reason);
                }
            }
        });
    }

    /** True when the TV has finished the handshake and can take key presses. */
    public boolean isReady() {
        return ready && client != null && client.isConnected();
    }

    /**
     * Writes one key press. A press that reached the socket counts as sent: the protocol has no
     * acknowledgement for keys, and the TV applies them when it can.
     */
    public boolean sendKey(int keyCode) {
        RemoteClient session = client;
        if (session == null) {
            return false;
        }
        try {
            session.sendKey(keyCode);
            return true;
        } catch (IOException e) {
            CrashLog.log("sendKey failed: " + e);
            return false;
        } catch (RuntimeException e) {
            CrashLog.log("sendKey error: " + e);
            return false;
        }
    }

    public void disconnect() {
        stopped = true;
        ready = false;
        RemoteClient session = client;
        client = null;
        if (session != null) {
            session.close();
        }
    }
}
