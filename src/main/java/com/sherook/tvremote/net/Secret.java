package com.sherook.tvremote.net;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;

/**
 * The pairing secret.
 *
 * <p>The TV shows six hex characters: one checksum byte followed by a two-byte nonce. Both sides
 * hash their own RSA public key and the other side's, then the nonce:
 *
 * <pre>SHA-256(clientModulus, clientExponent, serverModulus, serverExponent, nonce)</pre>
 *
 * with unsigned big-endian encodings. The first byte of the digest must equal the checksum the TV
 * printed, which catches a mistyped code before anything is sent, and the whole digest is what the
 * phone sends back as the secret.
 */
public final class Secret {
    private Secret() {
    }

    public static byte[] compute(Identity identity, X509Certificate tvCertificate, String pairingCode)
            throws NoSuchAlgorithmException {
        if (tvCertificate == null) {
            throw new IllegalArgumentException("the TV certificate is required");
        }
        RSAPublicKey tvKey = (RSAPublicKey) tvCertificate.getPublicKey();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(identity.modulusBytes());
        digest.update(identity.exponentBytes());
        digest.update(Identity.unsigned(tvKey.getModulus()));
        digest.update(Identity.unsigned(tvKey.getPublicExponent()));
        digest.update(nonce(pairingCode));
        return digest.digest();
    }

    /**
     * Same digest, computed from a certificate alone. The TV side uses this to check a client it
     * has just met on the pairing port.
     */
    public static byte[] computeWithCertificate(java.security.cert.X509Certificate clientCertificate,
            X509Certificate tvCertificate, String pairingCode) throws NoSuchAlgorithmException {
        RSAPublicKey clientKey = (RSAPublicKey) clientCertificate.getPublicKey();
        RSAPublicKey tvKey = (RSAPublicKey) tvCertificate.getPublicKey();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(Identity.unsigned(clientKey.getModulus()));
        digest.update(Identity.unsigned(clientKey.getPublicExponent()));
        digest.update(Identity.unsigned(tvKey.getModulus()));
        digest.update(Identity.unsigned(tvKey.getPublicExponent()));
        digest.update(nonce(pairingCode));
        return digest.digest();
    }

    /** The two nonce bytes: characters 3..6 of the code, as hex. */
    public static byte[] nonce(String pairingCode) {
        String hex = pairingCode.substring(2);
        byte[] nonce = new byte[hex.length() / 2];
        for (int i = 0; i < nonce.length; i++) {
            nonce[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return nonce;
    }

    public static int checksum(String pairingCode) {
        return Integer.parseInt(pairingCode.substring(0, 2), 16);
    }

    public static boolean checksumMatches(byte[] digest, String pairingCode) {
        return digest.length > 0 && (digest[0] & 0xFF) == checksum(pairingCode);
    }

    /** Six hex characters, which is what the TV displays. */
    public static boolean isValidCode(String code) {
        if (code == null || code.length() != 6) {
            return false;
        }
        for (int i = 0; i < 6; i++) {
            if (Character.digit(code.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    static byte[] unsigned(BigInteger value) {
        return Identity.unsigned(value);
    }
}
