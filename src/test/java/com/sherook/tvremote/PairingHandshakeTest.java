package com.sherook.tvremote;

import com.sherook.tvremote.net.Identity;
import com.sherook.tvremote.net.PairingClient;
import com.sherook.tvremote.net.Secret;
import com.sherook.tvremote.net.ServerCertInfo;
import com.sherook.tvremote.net.TvErrors;
import com.sherook.tvremote.proto.Cursor;
import com.sherook.tvremote.proto.PairingMessages;
import com.sherook.tvremote.proto.Proto;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.security.cert.X509Certificate;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Runs the pairing handshake against a mock TV that speaks the same TLS and protobuf protocol on a
 * loopback socket. This exercises real framing, real TLS and the real message sequence; it is not a
 * substitute for testing against a physical TV.
 */
public class PairingHandshakeTest {
    private SSLServerSocket serverSocket;
    private Thread serverThread;
    private final AtomicReference<Throwable> serverFailure = new AtomicReference<Throwable>();
    private volatile String seenClientName;
    private volatile String seenServiceName;
    private volatile int seenEncodingType = -1;
    private volatile int seenSymbolLength = -1;

    @Before
    public void startServer() throws Exception {
        Identity serverIdentity = TestData.serverIdentity();
        serverSocket = (SSLServerSocket) TestData.serverContext(serverIdentity)
                .getServerSocketFactory().createServerSocket(0);
        serverSocket.setNeedClientAuth(true);
        serverSocket.setSoTimeout(15000);
    }

    @After
    public void stopServer() throws Exception {
        if (serverSocket != null) {
            serverSocket.close();
        }
        if (serverThread != null) {
            serverThread.join(5000);
        }
        if (serverFailure.get() != null) {
            throw new AssertionError("mock TV failed", serverFailure.get());
        }
    }

    private void servePairing(final String expectedCode, final int finalStatus) {
        serverThread = new Thread(() -> {
            try {
                SSLSocket socket = (SSLSocket) serverSocket.accept();
                socket.setSoTimeout(10000);
                InputStream in = socket.getInputStream();
                OutputStream out = socket.getOutputStream();

                byte[] request = Proto.readDelimited(in);
                Cursor cursor = new Cursor(request);
                cursor.nextField();
                cursor.readInt();
                cursor.nextField();
                cursor.readInt();
                assertEquals(PairingMessages.F_PAIRING_REQUEST, cursor.nextField());
                Cursor body = cursor.readMessage();
                assertEquals(1, body.nextField());
                seenServiceName = body.readString();
                assertEquals(2, body.nextField());
                seenClientName = body.readString();
                Proto.writeDelimited(out, ack("Living room TV"));

                byte[] options = Proto.readDelimited(in);
                Cursor optionsCursor = new Cursor(options);
                optionsCursor.nextField();
                optionsCursor.readInt();
                optionsCursor.nextField();
                optionsCursor.readInt();
                assertEquals(PairingMessages.F_OPTIONS, optionsCursor.nextField());
                Cursor optionsBody = optionsCursor.readMessage();
                assertEquals(1, optionsBody.nextField());
                Cursor encoding = optionsBody.readMessage();
                assertEquals(1, encoding.nextField());
                seenEncodingType = encoding.readInt();
                assertEquals(2, encoding.nextField());
                seenSymbolLength = encoding.readInt();
                Proto.writeDelimited(out, optionsEcho());

                byte[] configuration = Proto.readDelimited(in);
                assertNotNull(configuration);
                Proto.writeDelimited(out, configurationAck());

                byte[] secretFrame = Proto.readDelimited(in);
                if (secretFrame == null) {
                    socket.close();
                    return;
                }
                Cursor secretCursor = new Cursor(secretFrame);
                secretCursor.nextField();
                secretCursor.readInt();
                secretCursor.nextField();
                secretCursor.readInt();
                assertEquals(PairingMessages.F_SECRET, secretCursor.nextField());
                Cursor secretBody = secretCursor.readMessage();
                assertEquals(1, secretBody.nextField());
                byte[] received = secretBody.readBytes();

                if (finalStatus == PairingMessages.STATUS_OK) {
                    X509Certificate clientCertificate = clientCertificate(socket);
                    byte[] expected = Secret.computeWithCertificate(clientCertificate,
                            TestData.serverIdentity().certificate(), expectedCode);
                    assertEquals("the client must send the digest for the code", TestData.hex(expected),
                            TestData.hex(received));
                    Proto.writeDelimited(out, secretAck(received));
                } else {
                    Proto.writeDelimited(out, statusOnly(finalStatus));
                }
                socket.close();
            } catch (Throwable t) {
                serverFailure.set(t);
            }
        }, "mock-tv-pairing");
        serverThread.start();
    }

    @Test
    public void pairsWithTheCodeShownOnTheTv() throws Exception {
        servePairing(TestData.PAIRING_CODE, PairingMessages.STATUS_OK);
        Identity client = TestData.clientIdentity();
        PairingClient pairing = new PairingClient("127.0.0.1", client, "Sherook TV Remote 4F2A");
        pairing.setPortOverride(serverSocket.getLocalPort());
        pairing.begin();
        ServerCertInfo info = pairing.tvInfo();
        assertEquals("TCL B7K", info.name);
        assertEquals("AA:BB:CC:DD:EE:FF", info.macAddress);
        pairing.finish(TestData.PAIRING_CODE);
        pairing.close();
        assertEquals("atvremote", seenServiceName);
        assertEquals("Sherook TV Remote 4F2A", seenClientName);
        assertEquals(PairingMessages.ENCODING_HEXADECIMAL, seenEncodingType);
        assertEquals(6, seenSymbolLength);
    }

    @Test
    public void rejectsACodeWhoseChecksumDoesNotMatch() throws Exception {
        servePairing(TestData.PAIRING_CODE, PairingMessages.STATUS_OK);
        PairingClient pairing = new PairingClient("127.0.0.1", TestData.clientIdentity(), "phone");
        pairing.setPortOverride(serverSocket.getLocalPort());
        pairing.begin();
        try {
            pairing.finish("00B2C3");
            fail("expected the checksum to be rejected before anything is sent");
        } catch (TvErrors.PairingRejectedException expected) {
            assertTrue(expected.getMessage().contains("does not match"));
        } finally {
            pairing.close();
        }
    }

    @Test
    public void surfacesABadSecretFromTheTv() throws Exception {
        // A code whose checksum is self-consistent but which the TV did not issue: the client sends
        // its digest and the TV answers with STATUS_BAD_SECRET.
        byte[] digest = Secret.computeWithCertificate(TestData.clientIdentity().certificate(),
                TestData.serverIdentity().certificate(), "00FFFF");
        String code = String.format("%02X", digest[0] & 0xFF) + "FFFF";
        servePairing(TestData.PAIRING_CODE, PairingMessages.STATUS_BAD_SECRET);
        PairingClient pairing = new PairingClient("127.0.0.1", TestData.clientIdentity(), "phone");
        pairing.setPortOverride(serverSocket.getLocalPort());
        pairing.begin();
        try {
            pairing.finish(code);
            fail("expected the TV to reject the secret");
        } catch (TvErrors.PairingRejectedException expected) {
            assertEquals(PairingMessages.STATUS_BAD_SECRET, expected.status);
        } finally {
            pairing.close();
        }
    }

    private static X509Certificate clientCertificate(SSLSocket socket) throws Exception {
        try {
            return (X509Certificate) socket.getSession().getPeerCertificates()[0];
        } catch (javax.net.ssl.SSLPeerUnverifiedException e) {
            return TestData.clientIdentity().certificate();
        }
    }

    private static byte[] ack(String serverName) {
        return Proto.build(out -> {
            Proto.writeInt(out, PairingMessages.F_PROTOCOL_VERSION, PairingMessages.PROTOCOL_VERSION);
            Proto.writeInt(out, PairingMessages.F_STATUS, PairingMessages.STATUS_OK);
            Proto.writeMessage(out, PairingMessages.F_PAIRING_REQUEST_ACK,
                    Proto.build(inner -> Proto.writeString(inner, 1, serverName)));
        });
    }

    private static byte[] optionsEcho() {
        return Proto.build(out -> {
            Proto.writeInt(out, PairingMessages.F_PROTOCOL_VERSION, PairingMessages.PROTOCOL_VERSION);
            Proto.writeInt(out, PairingMessages.F_STATUS, PairingMessages.STATUS_OK);
            Proto.writeMessage(out, PairingMessages.F_OPTIONS,
                    Proto.build(inner -> {
                        Proto.writeMessage(inner, 1, Proto.build(encoding -> {
                            Proto.writeInt(encoding, 1, PairingMessages.ENCODING_HEXADECIMAL);
                            Proto.writeInt(encoding, 2, 6);
                        }));
                        Proto.writeInt(inner, 3, PairingMessages.ROLE_INPUT);
                    }));
        });
    }

    private static byte[] configurationAck() {
        return Proto.build(out -> {
            Proto.writeInt(out, PairingMessages.F_PROTOCOL_VERSION, PairingMessages.PROTOCOL_VERSION);
            Proto.writeInt(out, PairingMessages.F_STATUS, PairingMessages.STATUS_OK);
            Proto.writeMessage(out, PairingMessages.F_CONFIGURATION_ACK, new byte[0]);
        });
    }

    private static byte[] secretAck(byte[] secret) {
        return Proto.build(out -> {
            Proto.writeInt(out, PairingMessages.F_PROTOCOL_VERSION, PairingMessages.PROTOCOL_VERSION);
            Proto.writeInt(out, PairingMessages.F_STATUS, PairingMessages.STATUS_OK);
            Proto.writeMessage(out, PairingMessages.F_SECRET_ACK,
                    Proto.build(inner -> Proto.writeBytes(inner, 1, secret)));
        });
    }

    private static byte[] statusOnly(int status) {
        return Proto.build(out -> {
            Proto.writeInt(out, PairingMessages.F_PROTOCOL_VERSION, PairingMessages.PROTOCOL_VERSION);
            Proto.writeInt(out, PairingMessages.F_STATUS, status);
        });
    }
}
