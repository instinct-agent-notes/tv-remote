package com.sherook.tvremote.app;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds TVs on the local network through mDNS.
 *
 * <p>The Android TV Remote Service advertises {@code _androidtvremote2._tcp.} on the remote port
 * (6466), which is how the Google TV app and every third-party client find a set without scanning
 * the subnet. Multicast needs a Wi-Fi multicast lock on many phones, so one is held while browsing.
 */
public final class TvDiscovery {
    public static final String SERVICE_TYPE = "_androidtvremote2._tcp.";
    private static final String TAG = "TvDiscovery";

    public interface Listener {
        /** Called on the main thread with the current set of discovered TVs. */
        void onDevicesChanged(List<Found> devices);

        void onError(String message);
    }

    /** A TV seen on the network. */
    public static final class Found {
        public final String name;
        public final String host;
        public final int port;

        Found(String name, String host, int port) {
            this.name = name;
            this.host = host;
            this.port = port;
        }
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Found> found = new LinkedHashMap<String, Found>();
    private NsdManager nsdManager;
    private NsdManager.DiscoveryListener discoveryListener;
    private WifiManager.MulticastLock multicastLock;
    private Listener listener;

    public TvDiscovery(Context context) {
        this.context = context.getApplicationContext();
    }

    public void start(Listener listener) {
        CrashLog.log("discovery start");
        this.listener = listener;
        nsdManager = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (nsdManager == null) {
            notifyError("This phone has no network discovery service");
            return;
        }
        acquireMulticastLock();
        discoveryListener = new NsdManager.DiscoveryListener() {
            @Override
            public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                notifyError("Discovery could not start (error " + errorCode + ")");
            }

            @Override
            public void onStopDiscoveryFailed(String serviceType, int errorCode) {
                Log.w(TAG, "stop discovery failed " + errorCode);
            }

            @Override
            public void onDiscoveryStarted(String serviceType) {
                Log.i(TAG, "discovery started for " + serviceType);
            }

            @Override
            public void onDiscoveryStopped(String serviceType) {
                Log.i(TAG, "discovery stopped");
            }

            @Override
            public void onServiceFound(NsdServiceInfo serviceInfo) {
                if (!SERVICE_TYPE.equals(serviceInfo.getServiceType())) {
                    return;
                }
                resolve(serviceInfo);
            }

            @Override
            public void onServiceLost(NsdServiceInfo serviceInfo) {
                synchronized (found) {
                    found.remove(serviceInfo.getServiceName());
                }
                publish();
            }
        };
        try {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener);
        } catch (Throwable t) {
            CrashLog.log("discovery could not start: " + t);
            notifyError("Discovery is not available on this phone. Type the TV's IP address instead.");
        }
    }

    private void resolve(final NsdServiceInfo serviceInfo) {
        nsdManager.resolveService(serviceInfo, new NsdManager.ResolveListener() {
            @Override
            public void onResolveFailed(NsdServiceInfo info, int errorCode) {
                Log.w(TAG, "could not resolve " + info.getServiceName() + " (" + errorCode + ")");
            }

            @Override
            public void onServiceResolved(NsdServiceInfo info) {
                InetAddress address = info.getHost();
                if (address == null) {
                    return;
                }
                String host = address.getHostAddress();
                if (host == null) {
                    return;
                }
                synchronized (found) {
                    found.put(info.getServiceName(), new Found(info.getServiceName(), host, info.getPort()));
                }
                publish();
            }
        });
    }

    private void publish() {
        final List<Found> snapshot;
        synchronized (found) {
            snapshot = new ArrayList<Found>(found.values());
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                if (listener != null) {
                    listener.onDevicesChanged(snapshot);
                }
            }
        });
    }

    private void notifyError(final String message) {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (listener != null) {
                    listener.onError(message);
                }
            }
        });
    }

    private void acquireMulticastLock() {
        WifiManager wifi = (WifiManager) context.getApplicationContext()
                .getSystemService(Context.WIFI_SERVICE);
        if (wifi == null) {
            return;
        }
        multicastLock = wifi.createMulticastLock(TAG);
        multicastLock.setReferenceCounted(false);
        multicastLock.acquire();
    }

    public void stop() {
        if (nsdManager != null && discoveryListener != null) {
            try {
                nsdManager.stopServiceDiscovery(discoveryListener);
            } catch (Throwable ignored) {
                // already stopped, or the service went away with the network
            }
        }
        discoveryListener = null;
        if (multicastLock != null && multicastLock.isHeld()) {
            multicastLock.release();
        }
        multicastLock = null;
        synchronized (found) {
            found.clear();
        }
        listener = null;
    }
}
