package com.sherook.tvremote;

import com.sherook.tvremote.net.ServerCertInfo;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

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
    public void missingCertificateGivesEmptyInfo() {
        ServerCertInfo info = ServerCertInfo.from(null);
        assertNull(info.name);
        assertNull(info.macAddress);
    }
}
