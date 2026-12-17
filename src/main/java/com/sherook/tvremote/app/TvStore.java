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
        public final String name;
        public final String fingerprint;
        /** Wi-Fi MAC from the TV's certificate, used for Wake on LAN. May be empty. */
        public final String mac;

        public Device(String host, String name, String fingerprint) {
            this(host, name, fingerprint, "");
        }

        public Device(String host, String name, String fingerprint, String mac) {
            this.host = host;
            this.name = name;
            this.fingerprint = fingerprint;
            this.mac = mac == null ? "" : mac;
        }

        public Device withMac(String newMac) {
            return new Device(host, name, fingerprint, newMac);
        }

        String encode() {
            return escape(host) + "|" + escape(name) + "|" + escape(fingerprint) + "|"
                    + escape(mac);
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
            return new Device(unescape(parts[0]), unescape(parts[1]), unescape(parts[2]),
                    unescape(parts[3]));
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
