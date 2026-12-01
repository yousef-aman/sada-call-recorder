package com.android.org.conscrypt;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;

// Hidden API in the system's built-in Conscrypt; compile-only, not packaged in the APK
public final class Conscrypt {
    private Conscrypt() {
    }

    public static byte[] exportKeyingMaterial(SSLSocket socket, String label, byte[] context, int length)
            throws SSLException {
        throw new RuntimeException("Stub!");
    }
}
