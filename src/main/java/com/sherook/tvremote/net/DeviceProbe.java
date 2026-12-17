package com.sherook.tvremote.net;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;

/**
 * Answers "is this address an Android TV / Google TV set?" without pairing.
 *
 * <p>The pairing port (6467) starts TLS with any client certificate, so a successful handshake plus
 * a certificate whose subject carries a device name is a reliable sign of the Android TV Remote
 * Service. A device that answers on the port but fails TLS is something else on the network; a
 * device that does not answer at all is either off, blocked, or not an Android TV.
 */
public final class DeviceProbe {
    public enum Status {
        /** The Android TV remote service answered. */
        ANDROID_TV,
        /** Nothing answered on the pairing port. */
        NO_SERVICE,
        /** Something answered, but not with the Android TV remote service. */
        NOT_ANDROID_TV
    }

    public static final class Result {
        public final Status status;
        public final ServerCertInfo certificateInfo;
        public final String detail;
        /** SHA-256 of the answering certificate in hex, or null when nothing answered. */
        public final String fingerprint;

        public Result(Status status, ServerCertInfo certificateInfo, String detail) {
            this(status, certificateInfo, detail, null);
        }

        public Result(Status status, ServerCertInfo certificateInfo, String detail,
                      String fingerprint) {
            this.status = status;
            this.certificateInfo = certificateInfo;
            this.detail = detail;
            this.fingerprint = fingerprint;
        }

        public boolean isAndroidTv() {
            return status == Status.ANDROID_TV;
        }
    }

    private DeviceProbe() {
    }

    public static Result probe(String host, Identity identity, int timeoutMillis) {
        SSLSocket socket = null;
        try {
            socket = Tls.connect(Tls.clientContext(identity), host, PairingClient.PAIRING_PORT, timeoutMillis);
            X509Certificate certificate = Tls.peerCertificate(socket);
            ServerCertInfo info = ServerCertInfo.from(certificate);
            return new Result(Status.ANDROID_TV, info, null,
                    ServerCertInfo.fingerprintOf(certificate));
        } catch (SSLException e) {
            return new Result(Status.NOT_ANDROID_TV, null,
                    "the device answered on port " + PairingClient.PAIRING_PORT
                            + " but not with the Android TV remote service");
        } catch (IOException e) {
            return new Result(Status.NO_SERVICE, null,
                    "nothing answered on port " + PairingClient.PAIRING_PORT + " at " + host);
        } catch (GeneralSecurityException e) {
            return new Result(Status.NOT_ANDROID_TV, null, "TLS setup failed: " + e.getMessage());
        } finally {
            // Off the calling thread: a TLS close writes queued records, which Android refuses on
            // the main thread. The probe is quick, so the extra hand-off costs nothing.
            SocketCloser.closeQuietly(socket);
        }
    }
}
