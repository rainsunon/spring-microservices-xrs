package com.xrs.parking.gateway.reporting.worker.util;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * RFC4180-compliant CSV field escaper with minimal allocations.
 *
 * <p>
 * Rules:
 * </p>
 * <ul>
 * <li>If a field contains the delimiter, quote, CR or LF → quote the whole
 * field.</li>
 * <li>Inside quoted fields, the quote character is doubled.</li>
 * <li>Null becomes the configured {@code nullLiteral} (default: empty
 * string).</li>
 * </ul>
 *
 * <p>
 * Use this when you need CSV escaping without pulling in a full CSV library.
 * For high-throughput row emission, reuse a single {@link CsvEscaper} instance.
 * </p>
 */
public final class CsvEscaper {

    private final char delimiter;
    private final char quote;
    private final String nullLiteral;

    private CsvEscaper(char delimiter, char quote, String nullLiteral) {
        this.delimiter = delimiter;
        this.quote = quote;
        this.nullLiteral = nullLiteral == null ? "" : nullLiteral;
    }

    /**
     * Create an escaper with comma delimiter, double quote, and empty null literal.
     */
    public static CsvEscaper standard() {
        return new CsvEscaper(',', '"', "");
    }

    /** Create a custom escaper. */
    public static CsvEscaper of(char delimiter, char quote, String nullLiteral) {
        return new CsvEscaper(delimiter, quote, nullLiteral);
    }

    /**
     * Escape a value for CSV output.
     *
     * @param value the value or {@code null}
     * @return escaped representation; never {@code null}
     */
    public String escape(Object value) {
        if (value == null)
            return nullLiteral;
        String s = String.valueOf(value);
        if (s.isEmpty())
            return s;

        // Detect whether quoting is necessary
        boolean needsQuote = false;
        for (int i = 0, n = s.length(); i < n; i++) {
            char ch = s.charAt(i);
            if (ch == delimiter || ch == quote || ch == '\n' || ch == '\r') {
                needsQuote = true;
                break;
            }
        }
        if (!needsQuote)
            return s;

        // Quote and double internal quotes
        StringBuilder sb = new StringBuilder(s.length() + 8);
        sb.append(quote);
        for (int i = 0, n = s.length(); i < n; i++) {
            char ch = s.charAt(i);
            if (ch == quote)
                sb.append(quote);
            sb.append(ch);
        }
        sb.append(quote);
        return sb.toString();
    }

    /**
     * Escape a full record (row) into a char sequence using the provided buffer.
     * The buffer is cleared and reused to avoid allocations.
     */
    public StringBuilder escapeRow(Object[] fields, StringBuilder buffer, String newline) {
        Objects.requireNonNull(fields, "fields");
        Objects.requireNonNull(buffer, "buffer");
        buffer.setLength(0);
        for (int i = 0; i < fields.length; i++) {
            if (i > 0)
                buffer.append(delimiter);
            buffer.append(escape(fields[i]));
        }
        if (newline != null)
            buffer.append(newline);
        return buffer;
    }
}
