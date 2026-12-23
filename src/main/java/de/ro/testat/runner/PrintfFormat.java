package de.ro.testat.runner;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a printf format into plain text and conversions like %5d, %-3d, %08x, %ld. Used by {@link CChecker}
 * (do the arguments fit?) and {@link CInterpreter} (output).
 *
 * <p>Sources: [ISO-C, sec. 7.21.6.1]. See SOURCES.md.
 */
final class PrintfFormat {

    /** Type of a part that is plain text (also %%). */
    static final char TEXT = '%';
    /** Type of a last part that ends before its letter, e.g. "%" or "%5". */
    static final char INCOMPLETE = '\0';

    /** Plain text or one conversion; text = as written in the format. */
    record Part(char type, String text, boolean left, boolean zeros, int width) {
    }

    private PrintfFormat() {
    }

    static List<Part> parse(String f) {
        List<Part> parts = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        int i = 0;
        while (i < f.length()) {
            if (f.charAt(i) != '%') {
                plain.append(f.charAt(i++));
                continue;
            }
            int start = i++;
            boolean left = false;
            boolean zeros = false;
            for (; i < f.length() && (f.charAt(i) == '-' || f.charAt(i) == '0'); i++) {
                left |= f.charAt(i) == '-';
                zeros |= f.charAt(i) == '0';
            }
            int width = 0;
            for (; i < f.length() && Character.isDigit(f.charAt(i)); i++) {
                width = Math.min(width * 10 + (f.charAt(i) - '0'), 1000);
            }
            while (i < f.length() && f.charAt(i) == 'l') {
                i++; // long: everything is int here
            }
            char type = i < f.length() ? f.charAt(i++) : INCOMPLETE;
            if (type == '%') {
                plain.append('%');
                continue;
            }
            if (plain.length() > 0) {
                parts.add(new Part(TEXT, plain.toString(), false, false, 0));
                plain.setLength(0);
            }
            parts.add(new Part(type, f.substring(start, i), left, zeros, width));
        }
        if (plain.length() > 0) {
            parts.add(new Part(TEXT, plain.toString(), false, false, 0));
        }
        return parts;
    }
}
