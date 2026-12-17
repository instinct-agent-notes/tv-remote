package com.sherook.tvremote;

import com.sherook.tvremote.app.DeviceMatch;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * A TV that moved to a new address is still the same TV.
 *
 * <p>He probed 192.168.1.6 after the set had been paired at 192.168.1.4. Pinning the old address
 * leaves the app talking to nothing, so the rules that decide "same set" are checked here rather
 * than only on a real network.
 */
public class DeviceMatchTest {
    @Test
    public void macsMatchAcrossSeparatorsAndCase() {
        assertTrue(DeviceMatch.sameMac("AA:BB:CC:DD:EE:FF", "aa-bb-cc-dd-ee-ff"));
        assertTrue(DeviceMatch.sameMac("AABBCCDDEEFF", "aa:bb:cc:dd:ee:ff"));
        assertFalse(DeviceMatch.sameMac("AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:00"));
    }

    @Test
    public void aDeviceNameIsNeverTreatedAsAMac() {
        // The bug behind this release: a description sat in the MAC field.
        assertFalse(DeviceMatch.sameMac("G10_4K_GB/G10/Smart TV Pro", "G10_4K_GB/G10/Smart TV Pro"));
    }

    @Test
    public void fingerprintsIdentifyTheSet() {
        String fingerprint = "2fe0b708a4daf33dffee5f28640e7931f7736d5211ab4618a178fff6c411b213";
        assertTrue(DeviceMatch.sameFingerprint(fingerprint, fingerprint.toUpperCase()));
        assertFalse(DeviceMatch.sameFingerprint(fingerprint, "00"));
        assertFalse(DeviceMatch.sameFingerprint(null, fingerprint));
    }

    @Test
    public void aSetRememberedByFingerprintSurvivesANewAddressAndName() {
        String fingerprint = "2fe0b708a4daf33dffee5f28640e7931f7736d5211ab4618a178fff6c411b213";
        // Same certificate, new address, and the name the router advertises has changed.
        assertTrue(DeviceMatch.sameSet(fingerprint, "", "G10_4K_GB",
                fingerprint, null, "G10_4K_GB-2"));
        // Different set, same name: the fingerprint decides.
        assertFalse(DeviceMatch.sameSet(fingerprint, "", "G10_4K_GB",
                "1111111111111111111111111111111111111111111111111111111111111111", null,
                "G10_4K_GB"));
    }

    @Test
    public void anEntryWithNoIdentityFallsBackToItsName() {
        assertTrue(DeviceMatch.sameSet("", "", "G10_4K_GB", null, null, "g10_4k_gb"));
        assertFalse(DeviceMatch.sameSet("", "", "G10_4K_GB", null, null, "Bedroom TV"));
    }

    @Test
    public void anEmptyMacNeverMatches() {
        // Plenty of TVs send no MAC at all; two unknowns are not the same set.
        assertFalse(DeviceMatch.sameMac("", ""));
        assertFalse(DeviceMatch.sameMac(null, "AA:BB:CC:DD:EE:FF"));
    }

    @Test
    public void namesMatchWithTheBonjourSuffix() {
        assertTrue(DeviceMatch.sameName("G10_4K_GB", "g10_4k_gb"));
        assertTrue(DeviceMatch.sameName("G10_4K_GB", "G10_4K_GB-1234"));
        assertFalse(DeviceMatch.sameName("G10_4K_GB", "Bedroom TV"));
        assertFalse(DeviceMatch.sameName("TV", "TV-2"));
    }

    @Test
    public void hostChangesOnlyCountWhenTheAddressIsReallyDifferent() {
        assertTrue(DeviceMatch.hostChanged("192.168.1.4", "192.168.1.6"));
        assertFalse(DeviceMatch.hostChanged("192.168.1.6", "192.168.1.6"));
        assertFalse(DeviceMatch.hostChanged("192.168.1.6", " 192.168.1.6 "));
        assertFalse(DeviceMatch.hostChanged("192.168.1.6", ""));
        assertFalse(DeviceMatch.hostChanged("192.168.1.6", null));
        assertTrue(DeviceMatch.hostChanged(null, "192.168.1.6"));
    }
}
