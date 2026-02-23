package com.xrs.parking.gateway.reporting.worker.service;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Small helper for output compression selection and stream wrapping.
 *
 * <p>
 * Currently supports <b>NONE</b> and <b>GZIP</b> to match API contract. The
 * implementation
 * intentionally keeps defaults conservative and portable.
 * </p>
 */
@Service
public class CompressionService {

    /** Buffer size for I/O wrapping (bytes). */
    private final int bufferSize;

    public CompressionService(@Value("${export.bufferSize:65536}") int bufferSize) {
        this.bufferSize = Math.max(8192, bufferSize);
    }

    /** Supported types in worker. */
    public enum Type {
        NONE, GZIP;

        public static Type fromString(String s) {
            if (s == null)
                return NONE;
            return switch (s.trim().toUpperCase(Locale.ROOT)) {
                case "GZIP" -> GZIP;
                default -> NONE;
            };
        }
    }

    /** Return file extension for the compression type (without dot). */
    public String extension(Type type) {
        return type == Type.GZIP ? "csv.gz" : "csv";
    }

    /**
     * Wrap the provided stream according to compression type.
     * <ul>
     * <li>Always applies a {@link BufferedOutputStream} with configured buffer
     * size.</li>
     * <li>For {@code GZIP}, wraps in a {@link GZIPOutputStream} (default
     * level).</li>
     * </ul>
     * Caller remains owner of the returned stream and must close it.
     */
    public OutputStream wrap(OutputStream out, Type type) throws IOException {
        Objects.requireNonNull(out, "out");
        OutputStream wrapped = new BufferedOutputStream(out, bufferSize);
        if (type == Type.GZIP) {
            // Use large internal buffer to reduce CPU/context switches
            wrapped = new GZIPOutputStream(wrapped, bufferSize);
        }
        return wrapped;
    }
}
