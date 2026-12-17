package com.sherook.tvremote.app;

/**
 * Decides whether a TV seen on the network is one this phone already knows.
 *
 * <p>A set that gets a new address from the router is still the same set. The MAC in its certificate
 * is the reliable identity; the advertised name is the fallback for a set whose certificate does not
 * carry one. Keeping this here, without Android types, means the matching rules are covered by the
 * JVM tests instead of only by a real TV.
 */
public final class DeviceMatch {
    private DeviceMatch() {
    }

    /** Uppercases and strips separators, so "aa:bb:cc" and "AA-BB-CC" compare equal. */
    public static String normalizeMac(String mac) {
        return com.sherook.tvremote.net.ServerCertInfo.normalizeMac(mac);
    }

    /**
     * True when both strings name the same MAC.
     *
     * <p>Empty never matches, and neither does a value that is not a MAC: a device description in
     * the MAC field is exactly the bug this guards against.
     */
    public static boolean sameMac(String first, String second) {
        if (!com.sherook.tvremote.net.ServerCertInfo.looksLikeMac(first)
                || !com.sherook.tvremote.net.ServerCertInfo.looksLikeMac(second)) {
            return false;
        }
        return normalizeMac(first).equals(normalizeMac(second));
    }

    /** True when both are the same certificate fingerprint. Empty never matches. */
    public static boolean sameFingerprint(String first, String second) {
        if (first == null || second == null) {
            return false;
        }
        String a = normalizeMac(first);
        String b = normalizeMac(second);
        return a.length() >= 32 && a.equals(b);
    }

    /**
     * True when a stored TV and a TV seen on the network are the same set.
     *
     * <p>The certificate fingerprint decides it. The MAC is the second choice, for a set paired
     * before fingerprints were stored, and the advertised name is only the last resort, because a
     * name is a label and not an identity.
     */
    public static boolean sameSet(String storedFingerprint, String storedMac, String storedName,
                                  String seenFingerprint, String seenMac, String seenName) {
        if (sameFingerprint(storedFingerprint, seenFingerprint)) {
            return true;
        }
        if (sameMac(storedMac, seenMac)) {
            return true;
        }
        boolean noIdentityStored = (storedFingerprint == null || storedFingerprint.length() == 0)
                && (storedMac == null || storedMac.length() == 0);
        return noIdentityStored && sameName(storedName, seenName);
    }

    /**
     * True when both strings look like the same set's name.
     *
     * <p>Bonjour instance names carry a suffix the TV's certificate does not ("G10_4K_GB-1234"), so
     * one name containing the other counts, as long as the shorter one is long enough not to match
     * half the neighbourhood.
     */
    public static boolean sameName(String first, String second) {
        if (first == null || second == null) {
            return false;
        }
        String a = first.trim().toLowerCase(java.util.Locale.US);
        String b = second.trim().toLowerCase(java.util.Locale.US);
        if (a.length() == 0 || b.length() == 0) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        String shorter = a.length() <= b.length() ? a : b;
        String longer = shorter.equals(a) ? b : a;
        return shorter.length() >= 4 && longer.contains(shorter);
    }

    /** True when the address is a different, non-empty one from the stored address. */
    public static boolean hostChanged(String storedHost, String seenHost) {
        if (seenHost == null || seenHost.trim().length() == 0) {
            return false;
        }
        if (storedHost == null || storedHost.trim().length() == 0) {
            return true;
        }
        return !storedHost.trim().equals(seenHost.trim());
    }
}
