package com.sherook.tvremote.net;

import java.io.Closeable;
import java.io.IOException;

/**
 * The pairing operations a flow needs.
 *
 * <p>An interface so the flow that drives pairing can be run in the JVM tests without a socket, and
 * so a cancelled or rejected session can be replaced without the screen knowing.
 */
public interface PairingSession extends Closeable {
    /** Connects and negotiates the configuration. The TV shows its code during this call. */
    void begin() throws IOException;

    /** Completes pairing with the code shown on the TV. */
    void finish(String pairingCode) throws IOException;

    /** What the TV's certificate says about the set, or null before a connection exists. */
    ServerCertInfo tvInfo();

    /**
     * SHA-256 of the TV's certificate in hex: the durable identity of this set.
     *
     * <p>The certificate is what the TV keeps as the paired client's server identity and what it
     * presents on every later connection, so this survives a new address and a new name.
     */
    String fingerprint();

    /** True once this session has been closed and cannot be used again. */
    boolean isClosed();
}
