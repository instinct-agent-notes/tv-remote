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

    public static SSLContext clientContext(Identity identity) throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        keyStore.load(null, null);
        keyStore.setKeyEntry("client", identity.key(), KEYSTORE_PASSWORD.toCharArray(),
                new Certificate[] {identity.certificate()});
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keyStore, KEYSTORE_PASSWORD.toCharArray());

        TrustManager[] trustAll = new TrustManager[] {new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        }};

        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManagers.getKeyManagers(), trustAll, new SecureRandom());
        return context;
    }

    /** Opens a TLS connection, keeping only suites the TV's service still accepts. */
    public static SSLSocket connect(SSLContext context, String host, int port, int timeoutMillis)
            throws IOException {
        Socket plain = new Socket();
        plain.connect(new InetSocketAddress(host, port), timeoutMillis);
        plain.setSoTimeout(timeoutMillis);
        SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket(plain, host, port, true);
        socket.setUseClientMode(true);
        socket.setSoTimeout(timeoutMillis);
        String[] suites = acceptableSuites(socket.getSupportedCipherSuites());
        if (suites.length > 0) {
            socket.setEnabledCipherSuites(suites);
        }
        String[] protocols = acceptableProtocols(socket.getSupportedProtocols());
        if (protocols.length > 0) {
            socket.setEnabledProtocols(protocols);
        }
        socket.startHandshake();
        return socket;
    }

    private static String[] acceptableSuites(String[] supported) {
        List<String> allowed = new ArrayList<String>();
        for (String suite : supported) {
            if (suite.contains("_CBC_")) {
                continue;
            }
            allowed.add(suite);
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
