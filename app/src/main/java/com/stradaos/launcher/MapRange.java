package com.stradaos.launcher;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extremo exclusivo del tramo recibido y tamaño completo, ambos en bytes. */
final class MapRange {
    private static final Pattern RANGE = Pattern.compile("(?i)bytes +([0-9]+)-([0-9]+)/([0-9]+)");
    private MapRange() { }

    static long[] parse(String header, long offset, long length) throws IOException {
        Matcher m = RANGE.matcher(header == null ? "" : header.trim());
        if (m.matches()) {
            try {
                long start = Long.parseLong(m.group(1)), last = Long.parseLong(m.group(2)), total = Long.parseLong(m.group(3));
                if (start == offset && last >= start && last < total && (length < 0 || length == last - start + 1))
                    return new long[]{last + 1, total};
            } catch (NumberFormatException ignored) { }
        }
        throw new IOException("HTTP 206: Content-Range");
    }
}
