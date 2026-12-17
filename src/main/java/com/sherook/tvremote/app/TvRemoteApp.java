package com.sherook.tvremote.app;

import android.app.Application;

/** Installs the crash reporter before anything else can fail. */
public class TvRemoteApp extends Application {
    private TvConnection connection;
    private com.sherook.tvremote.net.Identity identity;

    /** The one connection object the whole UI shares. */
    public TvConnection connection() {
        return connection;
    }

    public com.sherook.tvremote.net.Identity identity() {
        return identity;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        com.sherook.tvremote.proto.RemoteMessages.setClientDevice(
                android.os.Build.MODEL, android.os.Build.MANUFACTURER,
                android.os.Build.VERSION.RELEASE);
        try {
            identity = new TvStore(this).identity();
        } catch (Exception e) {
            CrashLog.log("identity unavailable: " + e);
        }
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        connection = new TvConnection(new TvConnection.Factory() {
            @Override
            public TvConnection.Session open(String host) {
                return new RemoteClientSession(host, identity, connection);
            }
        }, new TvConnection.Dispatcher() {
            @Override
            public void post(Runnable action) {
                main.post(action);
            }
        });
        com.sherook.tvremote.net.ProtoLog.setSink(new com.sherook.tvremote.net.ProtoLog.Sink() {
            @Override
            public void add(String message) {
                ProtocolLog.add(message);
            }
        });
    }
}
