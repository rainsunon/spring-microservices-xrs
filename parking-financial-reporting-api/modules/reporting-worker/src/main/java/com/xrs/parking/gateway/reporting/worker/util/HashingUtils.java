
package com.xrs.parking.gateway.reporting.worker.util;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Small, dependency-free hashing/HMAC helpers for checksums and webhook
 * signatures.
 *
 * <p>
 * All methods are <b>thread-safe</b> (they create per-call digest/Mac
 * instances).
 * </p>
 */
public final class HashingUtils {

    private HashingUtils() {
    }

    // ------------------------- SHA-256 ------------------------------------------

    /** Compute SHA-256 and return hex (lowercase). */
    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return toHex(md.digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Compute SHA-256 over a UTF-8 string and return hex (lowercase). */
    public static String sha256Hex(String data) {
        return sha256Hex(data.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Streamed SHA-256 for large payloads.
     * Caller must manage the stream lifecycle.
     */
    public static String sha256Hex(InputStream in) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int r;
            while ((r = in.read(buf)) != -1) {
                md.update(buf, 0, r);
            }
            return toHex(md.digest());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------- HMAC-SHA256 --------------------------------------

    /** HMAC-SHA256, output hex (lowercase). */
    public static String hmacSha256Hex(String secret, String data) {
        return toHex(hmacSha256(secret, data));
    }

    /** HMAC-SHA256, output Base64 (RFC 4648). */
    public static String hmacSha256Base64(String secret, String data) {
        return Base64.getEncoder().encodeToString(hmacSha256(secret, data));
    }

    private static byte[] hmacSha256(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------- Timing-safe compare ------------------------------

    /**
     * Constant-time equality for secrets/tokens (length-safe).
     * Returns {@code true} only if both strings are non-null and identical.
     */
    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null)
            return false;
        byte[] x = a.getBytes(StandardCharsets.UTF_8);
        byte[] y = b.getBytes(StandardCharsets.UTF_8);
        if (x.length != y.length)
            return false;
        int res = 0;
        for (int i = 0; i < x.length; i++) {
            res |= x[i] ^ y[i];
        }
        return res == 0;
    }

    // ------------------------- Helpers -----------------------------------------

    /** Convert bytes to lowercase hex string. */
    public static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        final char[] HEX = "0123456789abcdef".toCharArray();
        for (int i = 0, j = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[j++] = HEX[v >>> 4];
            out[j++] = HEX[v & 0x0F];
        }
        return new String(out);
    }
}

