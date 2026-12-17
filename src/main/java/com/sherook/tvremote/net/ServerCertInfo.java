package com.sherook.tvremote.net;

import java.security.cert.X509Certificate;

/**
 * What the TV tells us about itself in its certificate subject.
 *
 * <p>The Android TV Remote Service presents a self-signed certificate whose subject carries the
 * device name in CN and, on some sets, the Wi-Fi MAC address in the dnQualifier attribute.
 *
 * <p>The dnQualifier is not reliable: a TCL set fills it with a device description
 * ("G10_4K_GB/G10/Smart TV Pro"), not a MAC. That text used to be stored as the TV's MAC address,
 * which is a name pretending to be an identifier. It is kept here as
 * {@link #hardwareDescriptor}, and {@link #macAddress} is only ever set when the value really is a
 * MAC.
 */
public final class ServerCertInfo {
    public final String name;
    /** The Wi-Fi MAC address, or null when the certificate does not carry a usable one. */
    public final String macAddress;
    /** The raw dnQualifier text, which on some sets is a description rather than a MAC. */
    public final String hardwareDescriptor;

    public ServerCertInfo(String name, String macAddress) {
        this(name, macAddress, null);
    }

    public ServerCertInfo(String name, String macAddress, String hardwareDescriptor) {
        this.name = name;
        this.macAddress = looksLikeMac(macAddress) ? macAddress.trim() : null;
        this.hardwareDescriptor = hardwareDescriptor;
    }

    public static ServerCertInfo from(X509Certificate certificate) {
        if (certificate == null) {
            return new ServerCertInfo(null, null, null);
        }
        String dn = certificate.getSubjectX500Principal().getName(javax.security.auth.x500.X500Principal.RFC2253);
        String descriptor = attribute(dn, "DNQ");
        return new ServerCertInfo(attribute(dn, "CN"), descriptor, descriptor);
    }

    /**
     * The durable identity of a set: the SHA-256 of its certificate, in hex.
     *
     * <p>The certificate is what the TV presents on every connection and what pairing stores on the
     * TV, so its fingerprint identifies the set without depending on an address or a name.
     */
    public static String fingerprintOf(X509Certificate certificate) {
        if (certificate == null) {
            return null;
        }
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(certificate.getEncoded());
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format(java.util.Locale.US, "%02X", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** True when the text is a MAC address: twelve hex digits, optionally separated by : or -. */
    public static boolean looksLikeMac(String value) {
        if (value == null) {
            return false;
        }
        String hex = normalizeMac(value);
        if (hex.length() != 12) {
            return false;
        }
        for (int i = 0; i < hex.length(); i++) {
            if (Character.digit(hex.charAt(i), 16) < 0) {
                return false;
            }
        }
        // A run of twelve letters and digits with no separators is also how a name can look, so
        // require either the separators or a value that is only hex characters.
        String trimmed = value.trim();
        if (trimmed.length() == 12) {
            return true;
        }
        return trimmed.length() == 17
                && (trimmed.charAt(2) == ':' || trimmed.charAt(2) == '-');
    }

    /** Uppercases and strips the separators of a MAC address. */
    public static String normalizeMac(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                builder.append(Character.toUpperCase(c));
            }
        }
        return builder.toString();
    }

    public static String attribute(String dn, String key) {
        String[] parts = split(dn);
        for (String part : parts) {
            int equals = part.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String name = part.substring(0, equals).trim();
            if (matches(name, key)) {
                return decodeValue(unescape(part.substring(equals + 1).trim()));
            }
        }
        return null;
    }

    /** Accepts the attribute's keyword or its OID, as different platforms print either. */
    private static boolean matches(String name, String wanted) {
        if (name.equalsIgnoreCase(wanted)) {
            return true;
        }
        if ("CN".equalsIgnoreCase(wanted)) {
            return name.equals("2.5.4.3") || name.equalsIgnoreCase("commonName");
        }
        if ("DNQ".equalsIgnoreCase(wanted)) {
            return name.equals("2.5.4.46") || name.equalsIgnoreCase("dnQualifier");
        }
        return false;
    }

    /**
     * Values that the platform could not map to a keyword come back as {@code #} followed by the DER
     * encoding of the value, e.g. a PrintableString. Pull the text back out of it.
     */
    static String decodeValue(String value) {
        if (value == null || value.length() < 4 || value.charAt(0) != '#') {
            return value;
        }
        try {
            String hex = value.substring(1);
            byte[] der = new byte[hex.length() / 2];
            for (int i = 0; i < der.length; i++) {
                der[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
            }
            int tag = der[0] & 0xFF;
            if (tag != 0x13 && tag != 0x0C && tag != 0x16 && tag != 0x1E && tag != 0x14) {
                return value;
            }
            int length = der[1] & 0xFF;
            int offset = 2;
            if ((length & 0x80) != 0) {
                int count = length & 0x7F;
                length = 0;
                for (int i = 0; i < count; i++) {
                    length = (length << 8) | (der[offset + i] & 0xFF);
                }
                offset += count;
            }
            if (offset + length > der.length) {
                return value;
            }
            if (tag == 0x1E) {
                StringBuilder out = new StringBuilder();
                for (int i = 0; i + 1 < length; i += 2) {
                    out.append((char) (((der[offset + i] & 0xFF) << 8) | (der[offset + i + 1] & 0xFF)));
                }
                return out.toString();
            }
            return new String(der, offset, length, "UTF-8");
        } catch (RuntimeException e) {
            return value;
        } catch (java.io.UnsupportedEncodingException e) {
            return value;
        }
    }

    /** Splits an RFC 2253 DN on commas that are not escaped and not inside a quoted value. */
    private static String[] split(String dn) {
        java.util.List<String> parts = new java.util.ArrayList<String>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < dn.length(); i++) {
            char c = dn.charAt(i);
            if (c == '\\' && i + 1 < dn.length()) {
                current.append(c).append(dn.charAt(++i));
                continue;
            }
            if (c == '"') {
                quoted = !quoted;
                current.append(c);
                continue;
            }
            if (c == ',' && !quoted) {
                parts.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        if (current.length() > 0) {
            parts.add(current.toString());
        }
        return parts.toArray(new String[0]);
    }

    private static String unescape(String value) {
        if (value.length() >= 2 && value.charAt(0) == '"' && value.charAt(value.length() - 1) == '"') {
            value = value.substring(1, value.length() - 1);
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                if (next == ' ' || next == ',' || next == '=' || next == '+' || next == '"' || next == '\\') {
                    out.append(next);
                } else if (i + 1 < value.length()) {
                    try {
                        out.append((char) Integer.parseInt("" + next + value.charAt(++i), 16));
                    } catch (NumberFormatException e) {
                        out.append(next);
                    }
                } else {
                    out.append(next);
                }
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }
}
