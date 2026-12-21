package com.sherook.tvremote.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.sherook.tvremote.net.Identity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Persists the phone identity and the TVs it has paired with.
 *
 * <p>The identity file is the credential the TV remembers, so it lives in app-private storage and is
 * written once. Paired devices keep the TV's certificate fingerprint so a later connection can
 * notice if a different device answers at the same address.
 */
public final class TvStore {
    private static final String IDENTITY_FILE = "identity.bin";
    private static final String PREFS = "tvremote";
    private static final String KEY_LAST_HOST = "last_host";
    private static final String KEY_DEVICES = "devices";

    /** One paired TV. */
    public static final class Device {
        public final String host;
        /** The advertised name. A display label, never an identity. */
        public final String name;
        /** SHA-256 of the TV's certificate: the durable identity of this set. May be empty. */
        public final String fingerprint;
        /** Wi-Fi MAC, used for Wake on LAN. Empty unless it is really a MAC. */
        public final String mac;
        /** Where that MAC came from: "certificate", "network" (ARP) or "typed". */
        public final String macSource;

        public Device(String host, String name, String fingerprint) {
            this(host, name, fingerprint, "");
        }

        public Device(String host, String name, String fingerprint, String mac) {
            this(host, name, fingerprint, mac, "");
        }

        public Device(String host, String name, String fingerprint, String mac, String macSource) {
            this.host = host;
            this.name = name;
            this.fingerprint = fingerprint == null ? "" : fingerprint;
            boolean real = com.sherook.tvremote.net.ServerCertInfo.looksLikeMac(mac);
            this.mac = real ? mac : "";
            this.macSource = real && macSource != null ? macSource : "";
        }

        /** True when this entry knows which set it belongs to, not only where it was. */
        public boolean identityKnown() {
            return fingerprint.length() > 0 || mac.length() > 0;
        }

        public Device withMac(String newMac) {
            return new Device(host, name, fingerprint, newMac, macSource);
        }

        /** The same entry with a MAC and a note of where it came from. */
        public Device withMac(String newMac, String source) {
            return new Device(host, name, fingerprint, newMac, source);
        }

        String encode() {
            return escape(host) + "|" + escape(name) + "|" + escape(fingerprint) + "|"
                    + escape(mac) + "|" + escape(macSource);
        }

        static Device decode(String line) {
            String[] parts = line.split("\\|", -1);
            if (parts.length == 3) {
                // Older entries have no MAC.
                return new Device(unescape(parts[0]), unescape(parts[1]), unescape(parts[2]));
            }
            if (parts.length < 4) {
                return null;
            }
            String source = parts.length >= 5 ? unescape(parts[4]) : "";
            String host = unescape(parts[0]);
            String name = unescape(parts[1]);
            String fingerprint = unescape(parts[2]);
            String fourth = unescape(parts[3]);
            if (!com.sherook.tvremote.net.ServerCertInfo.looksLikeMac(fourth)) {
                // Entries written before 1.2.2 stored whatever the certificate's dnQualifier held,
                // which on a TCL set is a description like "G10_4K_GB/G10/Smart TV Pro". It is a
                // name, not an identity: keep the address, use the text as the display name when
                // there is none, and leave the identity unknown until the next pairing.
                if (name.length() == 0 && fourth.length() > 0) {
                    name = fourth;
                }
                return new Device(host, name, fingerprint, "", "");
            }
            return new Device(host, name, fingerprint, fourth, source);
        }

        private static String escape(String value) {
            return value == null ? "" : value.replace("\\", "\\\\").replace("|", "\\p");
        }

        private static String unescape(String value) {
            return value.replace("\\p", "|").replace("\\\\", "\\");
        }
    }

    private final Context context;

    public TvStore(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Loads the identity, generating one on first launch. */
    public Identity identity() throws IOException, GeneralSecurityException {
        File file = new File(context.getFilesDir(), IDENTITY_FILE);
        if (file.exists()) {
            byte[] stored = readAll(file);
            Identity restored = Identity.fromStoredBytes(stored);
            if (restored.isConsistent()) {
                return restored;
            }
            file.delete();
        }
        Identity identity = Identity.generate(Identity.newClientName());
        writeAll(file, identity.toStoredBytes());
        return identity;
    }

    public List<Device> devices() {
        String raw = prefs().getString(KEY_DEVICES, "");
        List<Device> devices = new ArrayList<Device>();
        if (raw == null || raw.length() == 0) {
            return devices;
        }
        for (String line : raw.split("\n")) {
            Device device = Device.decode(line);
            if (device != null && device.host.length() > 0) {
                devices.add(device);
            }
        }
        return devices;
    }

    /** The fingerprint stored for this address, or an empty string when there is none. */
    public String fingerprintFor(String host) {
        if (host == null) {
            return "";
        }
        for (Device device : devices()) {
            if (host.equals(device.host)) {
                return device.fingerprint == null ? "" : device.fingerprint;
            }
        }
        return "";
    }

    /**
     * Pins a TV that was paired before fingerprints were stored.
     *
     * <p>Called once, the first time a session reaches a TV whose entry has no fingerprint, so the
     * existing pairing keeps working and is pinned from then on. A later mismatch is refused.
     */
    public void rememberFingerprint(String host, String fingerprint) {
        if (host == null || fingerprint == null || fingerprint.length() == 0) {
            return;
        }
        Device current = null;
        for (Device device : devices()) {
            if (host.equals(device.host)) {
                current = device;
                break;
            }
        }
        if (current == null || current.fingerprint.length() > 0) {
            return;
        }
        remember(new Device(current.host, current.name, fingerprint, current.mac, current.macSource));
    }

    public void remember(Device device) {
        List<Device> devices = devices();
        List<Device> updated = new ArrayList<Device>();
        for (Device existing : devices) {
            if (!existing.host.equals(device.host)) {
                updated.add(existing);
            }
        }
        updated.add(device);
        StringBuilder builder = new StringBuilder();
        for (Device entry : updated) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(entry.encode());
        }
        prefs().edit().putString(KEY_DEVICES, builder.toString())
                .putString(KEY_LAST_HOST, device.host).apply();
    }

    /** The stored TV with this MAC, or null. The MAC is the set's identity across address changes. */
    public Device byMac(String mac) {
        for (Device device : devices()) {
            if (DeviceMatch.sameMac(device.mac, mac)) {
                return device;
            }
        }
        return null;
    }

    /** The stored TV with this certificate fingerprint, or null. */
    public Device byFingerprint(String fingerprint) {
        for (Device device : devices()) {
            if (DeviceMatch.sameFingerprint(device.fingerprint, fingerprint)) {
                return device;
            }
        }
        return null;
    }

    /** The stored TV advertising this name, or null. */
    public Device byName(String name) {
        for (Device device : devices()) {
            if (DeviceMatch.sameName(device.name, name)) {
                return device;
            }
        }
        return null;
    }

    /**
     * Moves a known TV to a new address, keeping its name, fingerprint and MAC.
     *
     * <p>Routers hand out a different address after a reboot or a lease expiry often enough that
     * pinning the address he first paired with would leave the app talking to nothing. Returns true
     * when the stored address actually changed.
     */
    public boolean adoptHost(Device device, String newHost) {
        if (device == null || !DeviceMatch.hostChanged(device.host, newHost)) {
            return false;
        }
        remember(new Device(newHost.trim(), device.name, device.fingerprint, device.mac));
        return true;
    }

    public void forget(String host) {
        StringBuilder builder = new StringBuilder();
        for (Device device : devices()) {
            if (device.host.equals(host)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(device.encode());
        }
        prefs().edit().putString(KEY_DEVICES, builder.toString()).apply();
    }

    public String lastHost() {
        return prefs().getString(KEY_LAST_HOST, null);
    }

    public Device lastDevice() {
        String host = lastHost();
        for (Device device : devices()) {
            if (device.host.equals(host)) {
                return device;
            }
        }
        return null;
    }

    private SharedPreferences prefs() {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static byte[] readAll(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void writeAll(File file, byte[] data) throws IOException {
        FileOutputStream out = new FileOutputStream(file);
        try {
            out.write(data);
            out.getFD().sync();
        } finally {
            out.close();
        }
    }

    /** Empty list helper so callers never see null. */
    public static List<Device> none() {
        return Collections.emptyList();
    }
}
