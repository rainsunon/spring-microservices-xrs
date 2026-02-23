package com.xrs.parking.gateway.reporting.worker.job.step;

import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.GZIPOutputStream;

/**
 * High-performance RFC4180 CSV writer with:
 * <ul>
 * <li>Header row generation (from JDBC column labels).</li>
 * <li>Configurable delimiter/quote/newline, UTF-8 (with optional BOM),
 * gzip.</li>
 * <li>Type-aware formatting (Timestamp/Date/Time/BigDecimal/Boolean).</li>
 * <li>Progress reporting & cooperative cancellation via
 * {@link ProgressListener}.</li>
 * </ul>
 *
 * <p>
 * Usage (from a Snowflake/ResultSet stream):
 * </p>
 *
 * <pre>{@code
 * var writer = CsvWriter.create();
 * var stats = writer.write(rs, outputStream, CsvWriter.Options.builder().gzip(true).build(), listener);
 * }</pre>
 *
 * <p>
 * <b>Thread-safety:</b> instances are stateless; you can reuse them across
 * threads.
 * </p>
 */
public final class CsvWriter {

    private CsvWriter() {
    }

    /** Factory method. */
    public static CsvWriter create() {
        return new CsvWriter();
    }

    /**
     * Stream the given {@link ResultSet} to CSV.
     *
     * <p>
     * The method does not close the provided {@link ResultSet} (caller owns it),
     * but it <b>does</b> close the provided {@link OutputStream} after writing.
     * </p>
     *
     * @param rs       JDBC cursor positioned before the first row
     * @param out      destination stream (will be closed)
     * @param opt      writer options (non-null)
     * @param listener progress callbacks (nullable → NOOP)
     * @return final {@link Stats}
     */
    public Stats write(ResultSet rs, OutputStream out, Options opt, ProgressListener listener)
            throws IOException, SQLException {
        Objects.requireNonNull(rs, "rs");
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(opt, "opt");
        final ProgressListener cb = Optional.ofNullable(listener).orElse(ProgressListener.NOOP);

        long bytes = 0;
        long rows = 0;
        boolean success = false;

        cb.onStart();
        try (OutputStream wrapped = wrap(out, opt);
                BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(wrapped, opt.charset), opt.bufferSize)) {

            ResultSetMetaData md = rs.getMetaData();
            final int cols = md.getColumnCount();

            if (opt.withBom && opt.charset.equals(StandardCharsets.UTF_8)) {
                // UTF-8 BOM (EF BB BF) — some spreadsheet tools expect this for UTF-8 CSV
                bw.write('\uFEFF');
            }

            // header
            if (opt.writeHeader) {
                for (int c = 1; c <= cols; c++) {
                    if (c > 1)
                        bw.write(opt.delimiter);
                    bw.write(escape(md.getColumnLabel(c), opt));
                }
                bw.write(opt.newline);
            }

            final AtomicLong sinceFlush = new AtomicLong(0);

            // rows
            while (rs.next()) {
                if (!cb.shouldContinue()) {
                    throw new InterruptedException("CSV writing cancelled by listener");
                }

                for (int c = 1; c <= cols; c++) {
                    if (c > 1)
                        bw.write(opt.delimiter);
                    Object v = rs.getObject(c);
                    bw.write(escape(format(v, opt), opt));
                }
                bw.write(opt.newline);
                rows++;

                // progress (row-level)
                if ((rows % opt.progressEveryRows) == 0) {
                    cb.onRow(rows);
                }

                // periodic flush to keep buffers moving and expose bytesWritten for tailing
                // clients
                if (sinceFlush.incrementAndGet() >= opt.flushEveryRows) {
                    bw.flush();
                    sinceFlush.set(0);
                    cb.onFlush(rows);
                }
            }

            // final flush
            bw.flush();
            success = true;
            // We cannot easily get precise byte count once wrapped in GZIP; report -1 if
            // gzip,
            // otherwise rely on caller (e.g., Files.size) for exact figure.
            bytes = opt.gzip ? -1 : -1; // unknown at this layer
            cb.onComplete(rows, bytes);
            return new Stats(rows, bytes);

        } catch (InterruptedException ie) {
            cb.onError(ie, rows, bytes);
            Thread.currentThread().interrupt();
            throw new IOException("CSV writing interrupted", ie);
        } catch (IOException ioe) {
            cb.onError(ioe, rows, bytes);
            throw ioe;
        } catch (RuntimeException re) {
            cb.onError(re, rows, bytes);
            throw re;
        } finally {
            if (!success) {
                // best-effort callback in case of failure paths not caught above
                // (onError is already called, so nothing more here)
            }
        }
    }

    // ------------------ Formatting & escaping -----------------------------------

    private static String format(Object v, Options opt) {
        if (v == null)
            return opt.nullLiteral;

        // Fast-path common JDBC types
        if (v instanceof Timestamp ts) {
            return opt.timestampFormatter.format(ts.toInstant().atZone(opt.zoneId));
        }
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (v instanceof java.sql.Time t) {
            return t.toLocalTime().toString();
        }
        if (v instanceof BigDecimal bd) {
            return bd.toPlainString();
        }
        if (v instanceof Boolean b) {
            return b ? opt.booleanTrue : opt.booleanFalse;
        }

        // Fallback to String.valueOf; Snowflake drivers often map VARIANT etc. to
        // Strings already
        return String.valueOf(v);
    }

    /**
     * RFC4180 escaping with configurable delimiter/newline/quote.
     * Quotes the field when it contains delimiter, quote, CR or LF.
     */
    private static String escape(String field, Options opt) {
        boolean needsQuote = false;
        int len = field.length();
        for (int i = 0; i < len; i++) {
            char ch = field.charAt(i);
            if (ch == opt.delimiter || ch == opt.quote || ch == '\n' || ch == '\r') {
                needsQuote = true;
                break;
            }
        }
        if (!needsQuote)
            return field;

        StringBuilder sb = new StringBuilder(len + 8);
        sb.append(opt.quote);
        for (int i = 0; i < len; i++) {
            char ch = field.charAt(i);
            if (ch == opt.quote)
                sb.append(opt.quote); // escape quote by doubling it
            sb.append(ch);
        }
        sb.append(opt.quote);
        return sb.toString();
    }

    private static OutputStream wrap(OutputStream out, Options opt) throws IOException {
        OutputStream curr = out;
        if (opt.buffered)
            curr = new BufferedOutputStream(curr, opt.bufferSize);
        if (opt.gzip)
            curr = new GZIPOutputStream(curr, opt.gzipBufferSize);
        return curr;
    }

    // ------------------ Options / Stats ----------------------------------------

    /** Immutable writer options with a fluent builder. */
    public static final class Options {
        // encoding & layout
        final Charset charset;
        final char delimiter;
        final char quote;
        final String newline;
        final boolean writeHeader;
        final boolean withBom;

        // buffering & flow control
        final boolean buffered;
        final int bufferSize;
        final boolean gzip;
        final int gzipBufferSize;
        final int flushEveryRows;
        final int progressEveryRows;

        // formatting
        final ZoneId zoneId;
        final DateTimeFormatter timestampFormatter;
        final String nullLiteral;
        final String booleanTrue;
        final String booleanFalse;

        private Options(Builder b) {
            this.charset = b.charset;
            this.delimiter = b.delimiter;
            this.quote = b.quote;
            this.newline = b.newline;
            this.writeHeader = b.writeHeader;
            this.withBom = b.withBom;
            this.buffered = b.buffered;
            this.bufferSize = b.bufferSize;
            this.gzip = b.gzip;
            this.gzipBufferSize = b.gzipBufferSize;
            this.flushEveryRows = b.flushEveryRows;
            this.progressEveryRows = b.progressEveryRows;
            this.zoneId = b.zoneId;
            this.timestampFormatter = b.timestampFormatter;
            this.nullLiteral = b.nullLiteral;
            this.booleanTrue = b.booleanTrue;
            this.booleanFalse = b.booleanFalse;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static final class Builder {
            private Charset charset = StandardCharsets.UTF_8;
            private char delimiter = ',';
            private char quote = '"';
            private String newline = "\n";
            private boolean writeHeader = true;
            private boolean withBom = false;

            private boolean buffered = true;
            private int bufferSize = 1 << 16; // 64 KiB
            private boolean gzip = false;
            private int gzipBufferSize = 1 << 16;
            private int flushEveryRows = 10_000; // flush every N rows
            private int progressEveryRows = 1_000; // call onRow every N rows

            private ZoneId zoneId = ZoneId.of("UTC");
            private DateTimeFormatter timestampFormatter = DateTimeFormatter.ISO_INSTANT.withZone(ZoneId.of("UTC"));
            private String nullLiteral = "";
            private String booleanTrue = "true";
            private String booleanFalse = "false";

            public Builder charset(Charset v) {
                this.charset = v;
                return this;
            }

            public Builder delimiter(char v) {
                this.delimiter = v;
                return this;
            }

            public Builder quote(char v) {
                this.quote = v;
                return this;
            }

            public Builder newline(String v) {
                this.newline = v;
                return this;
            }

            public Builder writeHeader(boolean v) {
                this.writeHeader = v;
                return this;
            }

            public Builder withBom(boolean v) {
                this.withBom = v;
                return this;
            }

            public Builder buffered(boolean v) {
                this.buffered = v;
                return this;
            }

            public Builder bufferSize(int v) {
                this.bufferSize = Math.max(8 * 1024, v);
                return this;
            }

            public Builder gzip(boolean v) {
                this.gzip = v;
                return this;
            }

            public Builder gzipBufferSize(int v) {
                this.gzipBufferSize = Math.max(8 * 1024, v);
                return this;
            }

            public Builder flushEveryRows(int v) {
                this.flushEveryRows = Math.max(1, v);
                return this;
            }

            public Builder progressEveryRows(int v) {
                this.progressEveryRows = Math.max(1, v);
                return this;
            }

            public Builder zoneId(ZoneId v) {
                this.zoneId = v;
                return this;
            }

            public Builder timestampFormatter(DateTimeFormatter v) {
                this.timestampFormatter = v;
                return this;
            }

            public Builder nullLiteral(String v) {
                this.nullLiteral = v == null ? "" : v;
                return this;
            }

            public Builder booleanTrue(String v) {
                this.booleanTrue = v;
                return this;
            }

            public Builder booleanFalse(String v) {
                this.booleanFalse = v;
                return this;
            }

            public Options build() {
                return new Options(this);
            }
        }
    }

    /**
     * Minimal result summary returned by
     * {@link #write(ResultSet, OutputStream, Options, ProgressListener)}.
     */
    public record Stats(long rowsWritten, long bytesWritten) {
    }
}
