package com.sherook.tvremote.net;

import java.io.IOException;

/** Failure modes that the UI needs to tell apart. */
public final class TvErrors {
    private TvErrors() {
    }

    /** The host did not answer on the pairing port: not an Android TV, or off, or blocked. */
    public static final class NoTvServiceException extends IOException {
        public NoTvServiceException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Something answered, but not with the Android TV remote service's TLS. */
    public static final class NotAndroidTvException extends IOException {
        public NotAndroidTvException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** The TV rejected the pairing code. */
    public static final class PairingRejectedException extends IOException {
        public final int status;

        public PairingRejectedException(String message, int status) {
            super(message);
            this.status = status;
        }
    }

    /** Something answered on the TV's address with a certificate this phone never paired with. */
    public static final class NotThePairedTvException extends IOException {
        public NotThePairedTvException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** The set answered, said it was booting, and never finished within the wait. */
    public static final class TvBootTimeoutException extends IOException {
        public TvBootTimeoutException(String message) {
            super(message);
        }
    }

    /** The pairing handshake broke off, e.g. the user cancelled on the TV. */
    public static final class PairingCancelledException extends IOException {
        public PairingCancelledException(String message) {
            super(message);
        }
    }
}
