package com.sherook.tvremote;

import com.sherook.tvremote.net.Identity;

import org.junit.Test;

import java.security.cert.X509Certificate;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class IdentityTest {
    @Test
    public void generatedCertificateIsUsableAndConsistent() throws Exception {
        Identity identity = Identity.generate("Sherook TV Remote 1234");
        X509Certificate certificate = identity.certificate();
        assertEquals("Sherook TV Remote 1234",
                certificate.getSubjectX500Principal().getName().contains("CN=Sherook TV Remote 1234")
                        ? "Sherook TV Remote 1234" : "missing");
        assertTrue(identity.isConsistent());
        assertEquals(256, identity.modulusBytes().length);
        assertArrayEquals(new byte[] {0x01, 0x00, 0x01}, identity.exponentBytes());
        long tenYears = 9L * 365 * 24 * 3600 * 1000;
        assertTrue(certificate.getNotAfter().getTime() - System.currentTimeMillis() > tenYears);
    }

    @Test
    public void storedFormRoundTrips() throws Exception {
        Identity identity = Identity.generate("Sherook TV Remote ABCD");
        byte[] stored = identity.toStoredBytes();
        Identity restored = Identity.fromStoredBytes(stored);
        assertTrue(restored.isConsistent());
        assertEquals(TestData.hex(identity.certificate().getEncoded()),
                TestData.hex(restored.certificate().getEncoded()));
        assertEquals(TestData.hex(identity.modulusBytes()), TestData.hex(restored.modulusBytes()));
    }

    @Test
    public void clientNamesAreUniquePerInstall() {
        assertNotEquals(Identity.newClientName(), Identity.newClientName());
    }

    @Test
    public void modulusEncodingDropsSignPadding() throws Exception {
        Identity identity = TestData.clientIdentity();
        byte[] modulus = identity.modulusBytes();
        assertTrue("no leading zero byte", modulus[0] != 0);
        assertEquals(256, modulus.length);
        assertArrayEquals(new byte[] {0x01, 0x00, 0x01}, identity.exponentBytes());
    }
}
