package com.sherook.tvremote.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Date;
import java.util.Locale;

/**
 * The phone's long-lived client identity: one RSA key and a self-signed certificate.
 *
 * <p>The TV remembers this certificate after pairing, so it must stay stable across app launches
 * and updates. It must also have a subject that is unique per install: the TV deletes any stored
 * certificate with the same subject DN when a new pairing arrives.
 */
public final class Identity {
    private static final int KEY_BITS = 2048;
    private static final int VALIDITY_YEARS = 10;

    private final PrivateKey privateKey;
    private final X509Certificate certificate;

    private Identity(PrivateKey privateKey, X509Certificate certificate) {
        this.privateKey = privateKey;
        this.certificate = certificate;
    }

    /** Builds an identity from an existing key and certificate (used by tests and by restore). */
    public static Identity of(PrivateKey privateKey, X509Certificate certificate) {
        return new Identity(privateKey, certificate);
    }

    public PrivateKey key() {
        return privateKey;
    }

    public X509Certificate certificate() {
        return certificate;
    }

    /** A subject common name that is unlikely to collide with another install. */
    public static String newClientName() {
        byte[] random = new byte[4];
        new SecureRandom().nextBytes(random);
        StringBuilder builder = new StringBuilder("Sherook TV Remote ");
        for (byte b : random) {
            builder.append(String.format(Locale.US, "%02X", b & 0xFF));
        }
        return builder.toString();
    }

    public static Identity generate(String commonName) throws GeneralSecurityException, IOException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(KEY_BITS);
        KeyPair pair = generator.generateKeyPair();
        X509Certificate certificate = selfSign(commonName, pair);
        return new Identity(pair.getPrivate(), certificate);
    }

    private static X509Certificate selfSign(String commonName, KeyPair pair)
            throws GeneralSecurityException, IOException {
        RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();
        byte[] signatureAlgorithm = Der.sequence(
                Der.oid(1, 2, 840, 113549, 1, 1, 11),
                Der.nullValue());
        byte[] name = Der.sequence(Der.set(Der.sequence(
                Der.oid(2, 5, 4, 3),
                Der.utf8(commonName))));
        Date notBefore = new Date(System.currentTimeMillis() - 24L * 3600 * 1000);
        Date notAfter = new Date(System.currentTimeMillis() + VALIDITY_YEARS * 365L * 24 * 3600 * 1000);
        byte[] validity = Der.sequence(Der.utcTime(notBefore), Der.utcTime(notAfter));

        byte[] publicKeyInfo = Der.sequence(
                Der.sequence(Der.oid(1, 2, 840, 113549, 1, 1, 1), Der.nullValue()),
                Der.bitString(Der.sequence(
                        Der.integer(publicKey.getModulus()),
                        Der.integer(publicKey.getPublicExponent()))));

        byte[] basicConstraints = Der.sequence(
                Der.oid(2, 5, 29, 19),
                Der.bool(true),
                Der.octetString(Der.sequence(Der.bool(true), Der.integer(0))));
        byte[] subjectAltName = Der.sequence(
                Der.oid(2, 5, 29, 17),
                Der.bool(false),
                Der.octetString(Der.sequence(Der.encode(0x82, commonName.getBytes("UTF-8")))));
        byte[] extensions = Der.explicit(3, Der.sequence(basicConstraints, subjectAltName));

        byte[] serial = new byte[8];
        new SecureRandom().nextBytes(serial);
        serial[0] = (byte) (serial[0] & 0x7F);
        BigInteger serialNumber = new BigInteger(1, serial).add(BigInteger.ONE);

        byte[] tbs = Der.sequence(
                Der.explicit(0, Der.integer(2)),
                Der.integer(serialNumber),
                signatureAlgorithm,
                name,
                validity,
                name,
                publicKeyInfo,
                extensions);

        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update(tbs);
        byte[] signature = signer.sign();

        byte[] certificate = Der.sequence(tbs, signatureAlgorithm, Der.bitString(signature));
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(certificate));
    }

    /** Unsigned big-endian bytes of the RSA modulus, as the pairing hash requires. */
    public byte[] modulusBytes() {
        return unsigned(((RSAPublicKey) certificate.getPublicKey()).getModulus());
    }

    /** Unsigned big-endian bytes of the RSA public exponent. */
    public byte[] exponentBytes() {
        return unsigned(((RSAPublicKey) certificate.getPublicKey()).getPublicExponent());
    }

    public static byte[] unsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        int start = 0;
        while (start < bytes.length - 1 && bytes[start] == 0) {
            start++;
        }
        if (start == 0) {
            return bytes;
        }
        byte[] trimmed = new byte[bytes.length - start];
        System.arraycopy(bytes, start, trimmed, 0, trimmed.length);
        return trimmed;
    }

    /** Serialised form for app-private storage: certificate DER plus PKCS#8 private key. */
    public byte[] toStoredBytes() throws IOException, GeneralSecurityException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        byte[] certificateBytes = certificate.getEncoded();
        byte[] keyBytes = privateKey.getEncoded();
        out.writeInt(certificateBytes.length);
        out.write(certificateBytes);
        out.writeInt(keyBytes.length);
        out.write(keyBytes);
        out.flush();
        return buffer.toByteArray();
    }

    public static Identity fromStoredBytes(byte[] stored) throws GeneralSecurityException, IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(stored));
        byte[] certificateBytes = new byte[in.readInt()];
        in.readFully(certificateBytes);
        byte[] keyBytes = new byte[in.readInt()];
        in.readFully(keyBytes);
        X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(certificateBytes));
        PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
        return new Identity(key, certificate);
    }

    /** True when the stored key really matches the stored certificate. */
    public boolean isConsistent() {
        try {
            RSAPublicKey publicKey = (RSAPublicKey) certificate.getPublicKey();
            if (!(privateKey instanceof RSAPrivateCrtKey)) {
                return false;
            }
            RSAPrivateCrtKey crt = (RSAPrivateCrtKey) privateKey;
            return publicKey.getModulus().equals(crt.getModulus())
                    && publicKey.getPublicExponent().equals(crt.getPublicExponent());
        } catch (RuntimeException e) {
            return false;
        }
    }
}
