package com.xrs.parking.gateway.reporting.worker.util;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Streaming SHA-256 utilities for files, streams, and on-the-fly output.
 *
 * <p>
 * Highlights:
 * </p>
 * <ul>
 * <li>{@link #compute(Path)} – stream a file, returning hex digest & size.</li>
 * <li>{@link #compute(InputStream)} – stream an input, returning hex digest &
 * size.</li>
 * <li>{@link #wrap(OutputStream)} – get an {@link OutputStream} that updates
 * the digest as you write.</li>
 * </ul>
 */
public final class Sha256Checksum {

    private Sha256Checksum() {
    }

    /** Result of a checksum computation. */
    public record Result(String hex, long sizeBytes) {
    }

    /** Compute SHA-256 over the given file path (streamed). */
    public static Result compute(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        try (InputStream in = Files.newInputStream(path)) {
            return compute(in);
        }
    }

    /**
     * Compute SHA-256 over the given input (callers own the stream lifecycle).
     * Reads in 64 KiB chunks.
     */
    public static Result compute(InputStream in) throws IOException {
        Objects.requireNonNull(in, "in");
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            long size = 0;
            int r;
            while ((r = in.read(buf)) != -1) {
                md.update(buf, 0, r);
                size += r;
            }
            return new Result(HexFormat.of().formatHex(md.digest()), size);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * Wrap an {@link OutputStream} so all bytes written update an internal SHA-256.
     * Call {@link Hasher#result()} after closing the stream to get the digest and
     * byte count.
     */
    public static Hasher wrap(OutputStream out) {
        Objects.requireNonNull(out, "out");
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            DigestOutputStream dos = new DigestOutputStream(out, md);
            return new Hasher(dos, md);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** Holder for a digesting OutputStream and access to the result. */
    public static final class Hasher extends FilterOutputStream {
        private final MessageDigest md;
        private long size;

        private Hasher(DigestOutputStream dos, MessageDigest md) {
            super(dos);
            this.md = md;
            this.size = 0L;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            super.write(b, off, len);
            size += len;
        }

        @Override
        public void write(int b) throws IOException {
            super.write(b);
            size += 1;
        }

        /**
         * Return the hex digest and total bytes written (call after closing for a
         * stable result).
         */
        public Result result() {
            byte[] digest = md.digest();
            return new Result(HexFormat.of().formatHex(digest), size);
        }
    }
}
