package de.ro.testat.web;

import java.util.List;

/**
 * Small JSON writer without a library (runs in TeaVM); adds commas itself.
 *
 * <pre>
 *   new Json().objekt().feld("ok", true).name("liste").liste().wert("a").wert("b").ende().ende().toString()
 *   -&gt; {"ok":true,"liste":["a","b"]}
 * </pre>
 *
 * <p>Sources: [RFC8259]. See QUELLEN.md.
 */
final class Json {

    private final StringBuilder sb = new StringBuilder();
    /** Per open bracket: does it already contain an element (then a comma before the next)? */
    private boolean[] hatElement = new boolean[16];
    private char[] klammer = new char[16];
    private int tiefe = -1;
    /** "name": was just written; the value follows without a comma. */
    private boolean nachName;

    /** Starts an object { ... }. */
    Json objekt() {
        return oeffne('{', '}');
    }

    /** Starts a list [ ... ]. */
    Json liste() {
        return oeffne('[', ']');
    }

    /** Closes the last started object or list. */
    Json ende() {
        sb.append(klammer[tiefe--]);
        return this;
    }

    /** Key in an object; exactly one value follows. */
    Json name(String name) {
        vorWert();
        sb.append(text(name)).append(':');
        nachName = true;
        return this;
    }

    /** String; null becomes null. */
    Json wert(String s) {
        vorWert();
        sb.append(s == null ? "null" : text(s));
        return this;
    }

    Json wert(long zahl) {
        vorWert();
        sb.append(zahl);
        return this;
    }

    Json wert(boolean b) {
        vorWert();
        sb.append(b);
        return this;
    }

    /** List of strings. */
    Json werte(List<String> liste) {
        liste();
        for (String s : liste) {
            wert(s);
        }
        return ende();
    }

    /** Inserts finished JSON unchanged. */
    Json roh(String json) {
        vorWert();
        sb.append(json);
        return this;
    }

    Json feld(String name, String wert) {
        return name(name).wert(wert);
    }

    Json feld(String name, long wert) {
        return name(name).wert(wert);
    }

    Json feld(String name, boolean wert) {
        return name(name).wert(wert);
    }

    Json feld(String name, List<String> werte) {
        return name(name).werte(werte);
    }

    @Override
    public String toString() {
        return sb.toString();
    }

    private Json oeffne(char auf, char zu) {
        vorWert();
        sb.append(auf);
        if (++tiefe == hatElement.length) {
            hatElement = java.util.Arrays.copyOf(hatElement, tiefe * 2);
            klammer = java.util.Arrays.copyOf(klammer, tiefe * 2);
        }
        hatElement[tiefe] = false;
        klammer[tiefe] = zu;
        return this;
    }

    /** Comma before another element on the same level (not right after "name":). */
    private void vorWert() {
        if (nachName) {
            nachName = false;
            return;
        }
        if (tiefe >= 0) {
            if (hatElement[tiefe]) {
                sb.append(',');
            }
            hatElement[tiefe] = true;
        }
    }

    /** String as a quoted JSON literal. */
    static String text(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        String h = Integer.toHexString(c);
                        sb.append("\\u").append("0".repeat(4 - h.length())).append(h);
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
