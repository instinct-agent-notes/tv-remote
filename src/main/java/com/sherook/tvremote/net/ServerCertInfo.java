package com.sherook.tvremote.net;

import java.security.cert.X509Certificate;

/**
 * What the TV tells us about itself in its certificate subject.
 *
 * <p>The Android TV Remote Service presents a self-signed certificate whose subject carries the
 * device name in CN and the Wi-Fi MAC address in the dnQualifier attribute, which is how the Google
 * TV app names discovered devices before pairing.
 */
public final class ServerCertInfo {
    public final String name;
    public final String macAddress;

    public ServerCertInfo(String name, String macAddress) {
        this.name = name;
        this.macAddress = macAddress;
    }

    public static ServerCertInfo from(X509Certificate certificate) {
        if (certificate == null) {
            return new ServerCertInfo(null, null);
        }
        String dn = certificate.getSubjectX500Principal().getName(javax.security.auth.x500.X500Principal.RFC2253);
        return new ServerCertInfo(attribute(dn, "CN"), attribute(dn, "DNQ"));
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
