package com.sherook.tvremote;

import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.Secret;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SecretTest {
    /**
     * The expected digest was produced independently with Python's hashlib over the RSA
     * modulus/exponent bytes that openssl prints for the same certificates.
     */
    @Test
    public void matchesAnIndependentlyComputedDigest() throws Exception {
        Identity client = TestData.clientIdentity();
        Identity server = TestData.serverIdentity();
        byte[] secret = Secret.compute(client, server.certificate(), TestData.PAIRING_CODE);
        assertEquals(TestData.textResource("expected-secret.hex"), TestData.hex(secret));
        assertTrue(Secret.checksumMatches(secret, TestData.PAIRING_CODE));
    }

    @Test
    public void nonceIsTheLastFourCharacters() {
        assertArrayEquals(new byte[] {(byte) 0xB2, (byte) 0xC3}, Secret.nonce("39B2C3"));
    }

    @Test
    public void aDifferentCodeGivesADifferentSecret() throws Exception {
        Identity client = TestData.clientIdentity();
        Identity server = TestData.serverIdentity();
        byte[] first = Secret.compute(client, server.certificate(), "39B2C3");
        byte[] second = Secret.compute(client, server.certificate(), "39FFFF");
        assertFalse(TestData.hex(first).equals(TestData.hex(second)));
        assertEquals(32, first.length);
    }

    @Test
    public void checksumCatchesMistypedCodes() throws Exception {
        Identity client = TestData.clientIdentity();
        Identity server = TestData.serverIdentity();
        byte[] secret = Secret.compute(client, server.certificate(), TestData.PAIRING_CODE);
        assertFalse("first two characters are the checksum",
                Secret.checksumMatches(secret, "00B2C3"));
        assertEquals(0x39, Secret.checksum("39B2C3"));
    }

    @Test
    public void validatesCodeShape() {
        assertTrue(Secret.isValidCode("39B2C3"));
        assertTrue(Secret.isValidCode("abcdef"));
        assertFalse(Secret.isValidCode("39B2C"));
        assertFalse(Secret.isValidCode("39B2C3 "));
        assertFalse(Secret.isValidCode("ZZB2C3"));
        assertFalse(Secret.isValidCode(null));
    }
}
