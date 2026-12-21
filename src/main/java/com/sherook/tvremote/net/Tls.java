package com.sherook.tvremote.net;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * TLS setup for the two TV ports.
 *
 * <p>Both ports require a client certificate and present a self-signed server certificate that
 * cannot be validated against any CA: before pairing there is nothing to pin, and the pairing
 * handshake itself is what authenticates the TV (the six-character code is derived from both
 * certificates). The client therefore trusts the presented certificate for the handshake and the
 * caller decides what to do with it.
 */
public final class Tls {
    private static final String KEYSTORE_PASSWORD = "tvremote";

    private Tls() {
    }

    /** Called once with the fingerprint of a TV that had none stored, so the app can keep it. */
    public interface FingerprintRecorder {
        void remember(String fingerprint);
    }

    /**
     * The suites the Android TV remote service actually negotiates.
     *
     * <p>An allowlist, not a denylist: anything the platform offers that is not named here stays
     * off, so a NULL or anonymous suite can never be selected.
     */
    private static final String[] ALLOWED_SUITES = {
            "TLS_AES_128_GCM_SHA256",
            "TLS_AES_256_GCM_SHA384",
            "TLS_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
    };

    /** No pin: pairing and discovery have nothing to compare against yet. */
    public static SSLContext clientContext(Identity identity) throws GeneralSecurityException, IOException {
        return clientContext(identity, "", null);
    }

    /**
     * A context that accepts exactly one TV.
     *
     * <p>With a stored fingerprint, any other certificate is refused during the handshake. With an
     * empty one, the first certificate seen is accepted and handed to the recorder once, so a TV
     * paired before fingerprints were stored keeps working and is pinned from then on.
     */
    public static SSLContext clientContext(Identity identity, final String expectedFingerprint,
            final FingerprintRecorder recorder) throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        keyStore.load(null, null);
        keyStore.setKeyEntry("client", identity.key(), KEYSTORE_PASSWORD.toCharArray(),
                new Certificate[] {identity.certificate()});
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keyStore, KEYSTORE_PASSWORD.toCharArray());

        TrustManager[] pinning = new TrustManager[] {new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                if (chain == null || chain.length == 0) {
                    throw new CertificateException("the TV presented no certificate");
                }
                String seen = ServerCertInfo.fingerprintOf(chain[0]);
                String expected = expectedFingerprint == null ? "" : expectedFingerprint.trim();
                if (expected.length() == 0) {
                    // Nothing pinned yet: this is the TV the person paired with a moment ago.
                    if (recorder != null && seen != null && seen.length() > 0) {
                        recorder.remember(seen);
                    }
                    return;
                }
                if (seen == null || !seen.equalsIgnoreCase(expected)) {
                    throw new CertificateException("not the paired TV");
                }
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        }};

        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManagers.getKeyManagers(), pinning, new SecureRandom());
        return context;
    }

    /** Opens a TLS connection, keeping only suites the TV's service still accepts. */
    public static SSLSocket connect(SSLContext context, String host, int port, int timeoutMillis)
            throws IOException {
        Socket plain = new Socket();
        try {
            plain.connect(new InetSocketAddress(host, port), timeoutMillis);
            plain.setSoTimeout(timeoutMillis);
            SSLSocket socket = (SSLSocket) context.getSocketFactory()
                    .createSocket(plain, host, port, true);
            socket.setUseClientMode(true);
            socket.setSoTimeout(timeoutMillis);
            String[] suites = allowedSuites(socket.getSupportedCipherSuites());
            if (suites.length > 0) {
                socket.setEnabledCipherSuites(suites);
            }
            String[] protocols = acceptableProtocols(socket.getSupportedProtocols());
            if (protocols.length > 0) {
                socket.setEnabledProtocols(protocols);
            }
            socket.startHandshake();
            return socket;
        } catch (IOException | RuntimeException e) {
            // A failed connect or handshake used to leave the plain socket open for the life of
            // the process. The TLS socket owns it only once createSocket has returned.
            SocketCloser.closeQuietly(plain);
            throw e;
        }
    }

    /** The supported suites that are also on the allowlist, in allowlist order. */
    private static String[] allowedSuites(String[] supported) {
        List<String> allowed = new ArrayList<String>();
        for (String suite : ALLOWED_SUITES) {
            for (String available : supported) {
                if (suite.equals(available)) {
                    allowed.add(suite);
                    break;
                }
            }
        }
        return allowed.toArray(new String[0]);
    }

    private static String[] acceptableProtocols(String[] supported) {
        List<String> allowed = new ArrayList<String>();
        for (String protocol : supported) {
            if ("TLSv1".equals(protocol) || "TLSv1.1".equals(protocol) || "SSLv3".equals(protocol)) {
                continue;
            }
            allowed.add(protocol);
        }
        return allowed.toArray(new String[0]);
    }

    public static X509Certificate peerCertificate(SSLSocket socket) throws IOException {
        try {
            Certificate[] chain = socket.getSession().getPeerCertificates();
            if (chain.length > 0 && chain[0] instanceof X509Certificate) {
                return (X509Certificate) chain[0];
            }
            return null;
        } catch (javax.net.ssl.SSLPeerUnverifiedException e) {
            return null;
        }
    }
}
