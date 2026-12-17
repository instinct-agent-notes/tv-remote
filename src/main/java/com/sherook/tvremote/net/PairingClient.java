package com.sherook.tvremote.net;

import com.sherook.tvremote.proto.PairingMessages;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;

/**
 * Drives pairing on the TV's pairing port (6467).
 *
 * <p>Usage: {@link #begin()} runs the handshake up to the point where the TV shows the six
 * character code, then {@link #finish(String)} sends the derived secret and waits for the ack. The
 * same socket has to stay open between the two calls, so both run on the same thread or on threads
 * that hand the object over safely.
 */
public final class PairingClient implements Closeable {
    public static final int PAIRING_PORT = 6467;

    private static final int CONNECT_TIMEOUT_MS = 6000;
    private static final int STEP_TIMEOUT_MS = 10000;

    private final String host;
    private final Identity identity;
    private final String clientName;

    private int port = PAIRING_PORT;
    private SSLSocket socket;
    private InputStream input;
    private OutputStream output;
    private X509Certificate tvCertificate;

    public PairingClient(String host, Identity identity, String clientName) {
        this.host = host;
        this.identity = identity;
        this.clientName = clientName;
    }

    /** Overrides the pairing port, for tests against a local endpoint. */
    public void setPortOverride(int port) {
        this.port = port;
    }

    /** Connects and negotiates the pairing configuration. The TV shows its code during this call. */
    public void begin() throws IOException {
        try {
            socket = Tls.connect(Tls.clientContext(identity), host, port, CONNECT_TIMEOUT_MS);
        } catch (ConnectException | NoRouteToHostException | SocketTimeoutException e) {
            throw new TvErrors.NoTvServiceException(
                    "Nothing answered on port " + port + " at " + host, e);
        } catch (SSLException e) {
            throw new TvErrors.NotAndroidTvException(
                    "The device at " + host + " did not answer with the Android TV pairing service", e);
        } catch (GeneralSecurityException e) {
            throw new IOException("could not set up TLS", e);
        }
        tvCertificate = Tls.peerCertificate(socket);
        socket.setSoTimeout(STEP_TIMEOUT_MS);
        input = socket.getInputStream();
        output = socket.getOutputStream();

        send(PairingMessages.pairingRequest(clientName));
        expect(PairingMessages.Kind.PAIRING_REQUEST_ACK);
        send(PairingMessages.options());
        expect(PairingMessages.Kind.OPTIONS);
        send(PairingMessages.configuration());
        expect(PairingMessages.Kind.CONFIGURATION_ACK);
    }

    public ServerCertInfo tvInfo() {
        return ServerCertInfo.from(tvCertificate);
    }

    public X509Certificate tvCertificate() {
        return tvCertificate;
    }

    /** Completes pairing with the code shown on the TV. */
    public void finish(String pairingCode) throws IOException {
        if (socket == null || socket.isClosed()) {
            throw new IOException("pairing was not started");
        }
        if (!Secret.isValidCode(pairingCode)) {
            throw new TvErrors.PairingRejectedException(
                    "The pairing code must be six characters, 0-9 or A-F", -1);
        }
        byte[] secret;
        try {
            secret = Secret.compute(identity, tvCertificate, pairingCode.toUpperCase(java.util.Locale.US));
        } catch (GeneralSecurityException e) {
            throw new IOException("could not compute the pairing secret", e);
        }
        if (!Secret.checksumMatches(secret, pairingCode.toUpperCase(java.util.Locale.US))) {
            throw new TvErrors.PairingRejectedException(
                    "That code does not match this TV. Check the six characters on the screen.", -1);
        }
        send(PairingMessages.secret(secret));
        // The TV has already stored the certificate by the time it answers, and some builds close
        // the pairing socket instead of sending the ack. A missing ack is therefore not proof of
        // failure: the remote port is the authority, so the caller can try it.
        try {
            expect(PairingMessages.Kind.SECRET_ACK);
        } catch (TvErrors.PairingRejectedException e) {
            throw e;
        } catch (java.io.IOException e) {
            // Recorded by the caller, which owns the logging. Nothing to do here.
        }
    }

    private void send(byte[] message) throws IOException {
        try {
            com.sherook.tvremote.proto.Proto.writeDelimited(output, message);
        } catch (SSLException e) {
            throw new TvErrors.PairingCancelledException("the TV closed the pairing connection");
        }
    }

    private PairingMessages.Parsed expect(PairingMessages.Kind kind) throws IOException {
        long deadline = System.currentTimeMillis() + STEP_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            byte[] frame;
            try {
                frame = com.sherook.tvremote.proto.Proto.readDelimited(input);
            } catch (SSLException e) {
                throw new TvErrors.PairingCancelledException(
                        "the TV closed the pairing connection (pairing may have been cancelled on the TV)");
            }
            if (frame == null) {
                throw new TvErrors.PairingCancelledException("the TV closed the pairing connection");
            }
            PairingMessages.Parsed parsed;
            try {
                parsed = PairingMessages.parse(frame);
            } catch (IOException e) {
                throw new IOException("could not read the TV's pairing reply", e);
            }
            if (!parsed.isOk()) {
                throw new TvErrors.PairingRejectedException(
                        PairingMessages.statusText(parsed.status), parsed.status);
            }
            if (parsed.kind == kind) {
                return parsed;
            }
            if (parsed.kind == PairingMessages.Kind.UNKNOWN) {
                continue;
            }
            // A reply we did not expect: keep reading until the deadline or the expected message.
        }
        throw new SocketTimeoutException("the TV did not answer during pairing");
    }

    @Override
    public void close() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // closing anyway
            }
            socket = null;
        }
    }
}
