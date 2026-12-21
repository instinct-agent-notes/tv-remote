package com.sherook.tvremote.app;

import android.app.Application;

/** Installs the crash reporter before anything else can fail. */
public class TvRemoteApp extends Application {
    private TvConnection connection;
    private PairingFlow pairingFlow;
    private com.sherook.tvremote.net.Identity identity;

    /** The one connection object the whole UI shares. */
    public TvConnection connection() {
        return connection;
    }

    /**
     * The one pairing flow. It lives here rather than in the pairing screen so a re-created screen
     * finds the same open session and the code entry it was in the middle of.
     */
    public PairingFlow pairingFlow() {
        return pairingFlow;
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
                final String pinned = new TvStore(TvRemoteApp.this).fingerprintFor(host);
                final String address = host;
                return new RemoteClientSession(host, identity, connection, pinned,
                        new com.sherook.tvremote.net.Tls.FingerprintRecorder() {
                            @Override
                            public void remember(String fingerprint) {
                                new TvStore(TvRemoteApp.this).rememberFingerprint(address,
                                        fingerprint);
                            }
                        });
            }
        }, new TvConnection.Dispatcher() {
            @Override
            public void post(Runnable action) {
                main.post(action);
            }
        });
        pairingFlow = new PairingFlow(
                new PairingFlow.Prober() {
                    @Override
                    public com.sherook.tvremote.net.DeviceProbe.Result probe(String host, int timeoutMillis) {
                        return com.sherook.tvremote.net.DeviceProbe.probe(host, identity, timeoutMillis);
                    }
                },
                new PairingFlow.Sessions() {
                    @Override
                    public com.sherook.tvremote.net.PairingSession open(String host) {
                        return new com.sherook.tvremote.net.PairingClient(
                                host, identity, com.sherook.tvremote.net.Identity.newClientName());
                    }
                },
                new PairingFlow.Dispatcher() {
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
