package com.sherook.tvremote;

import com.sherook.tvremote.net.ServerCertInfo;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ServerCertInfoTest {
    @Test
    public void readsNameAndMacFromTheTvCertificate() throws Exception {
        ServerCertInfo info = ServerCertInfo.from(TestData.serverIdentity().certificate());
        assertEquals("TCL B7K", info.name);
        assertEquals("AA:BB:CC:DD:EE:FF", info.macAddress);
    }

    @Test
    public void handlesEscapedSeparators() {
        assertEquals("Foo, Bar", ServerCertInfo.attribute("CN=Foo\\, Bar,DNQ=11:22:33:44:55:66", "CN"));
        assertEquals("11:22:33:44:55:66", ServerCertInfo.attribute("CN=Foo\\, Bar,DNQ=11:22:33:44:55:66", "DNQ"));
        assertNull(ServerCertInfo.attribute("CN=Only", "DNQ"));
    }

    @Test
    public void aDeviceDescriptionInTheQualifierIsNotAMac() {
        // His TCL fills the dnQualifier with "G10_4K_GB/G10/Smart TV Pro". That is a name, and the
        // app used to store it in the MAC field and label it as an address.
        ServerCertInfo info = new ServerCertInfo("G10", "G10_4K_GB/G10/Smart TV Pro",
                "G10_4K_GB/G10/Smart TV Pro");
        assertNull("a description is not a MAC", info.macAddress);
        assertEquals("G10_4K_GB/G10/Smart TV Pro", info.hardwareDescriptor);
        assertEquals("G10", info.name);
    }

    @Test
    public void macDetectionAcceptsOnlyRealMacs() {
        assertTrue(ServerCertInfo.looksLikeMac("AA:BB:CC:DD:EE:FF"));
        assertTrue(ServerCertInfo.looksLikeMac("aa-bb-cc-dd-ee-ff"));
        assertTrue(ServerCertInfo.looksLikeMac("AABBCCDDEEFF"));
        assertFalse(ServerCertInfo.looksLikeMac("G10_4K_GB/G10/Smart TV Pro"));
        assertFalse(ServerCertInfo.looksLikeMac("AA:BB:CC:DD:EE"));
        assertFalse(ServerCertInfo.looksLikeMac("AABBCCDDEEFF11"));
        assertFalse(ServerCertInfo.looksLikeMac("ZZ:BB:CC:DD:EE:FF"));
        assertFalse(ServerCertInfo.looksLikeMac(""));
        assertFalse(ServerCertInfo.looksLikeMac(null));
    }

    @Test
    public void theCertificateFingerprintIsStableAndHex() throws Exception {
        String first = ServerCertInfo.fingerprintOf(TestData.serverIdentity().certificate());
        String second = ServerCertInfo.fingerprintOf(TestData.serverIdentity().certificate());
        assertNotNull(first);
        assertEquals("SHA-256 in hex", 64, first.length());
        assertEquals(first, second);
        assertFalse("the TV and the phone are different certificates",
                first.equals(ServerCertInfo.fingerprintOf(TestData.clientIdentity().certificate())));
    }

    @Test
    public void missingCertificateGivesEmptyInfo() {
        ServerCertInfo info = ServerCertInfo.from(null);
        assertNull(info.name);
        assertNull(info.macAddress);
    }
}
