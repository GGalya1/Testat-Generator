package de.ro.testat.web;

import java.util.List;

/**
 * Kleiner JSON-Schreiber fuer die Antworten an die Webseite (WebApi, AutomatJson). Kommas setzt er selbst;
 * die Felder erscheinen in der Reihenfolge der Aufrufe. Bewusst ohne Bibliothek: laeuft so auch in TeaVM.
 *
 * <pre>
 *   new Json().objekt().feld("ok", true).name("liste").liste().wert("a").wert("b").ende().ende().toString()
 *   -&gt; {"ok":true,"liste":["a","b"]}
 * </pre>
 */
final class Json {

    private final StringBuilder sb = new StringBuilder();
    /** Je offener Klammer: steht darin schon ein Element (dann vor dem naechsten ein Komma)? */
    private boolean[] hatElement = new boolean[16];
    private char[] klammer = new char[16];
    private int tiefe = -1;
    /** Gerade wurde "name": geschrieben, der Wert folgt ohne Komma. */
    private boolean nachName;

    /** Beginnt ein Objekt { ... } (als Wert oder ganz aussen). */
    Json objekt() {
        return oeffne('{', '}');
    }

    /** Beginnt eine Liste [ ... ]. */
    Json liste() {
        return oeffne('[', ']');
    }

    /** Schliesst das zuletzt begonnene Objekt bzw. die Liste. */
    Json ende() {
        sb.append(klammer[tiefe--]);
        return this;
    }

    /** Schluessel in einem Objekt; danach genau ein Wert (wert, objekt, liste oder roh). */
    Json name(String name) {
        vorWert();
        sb.append(text(name)).append(':');
        nachName = true;
        return this;
    }

    /** Zeichenkette, null wird zu null. */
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

    /** Liste von Zeichenketten. */
    Json werte(List<String> liste) {
        liste();
        for (String s : liste) {
            wert(s);
        }
        return ende();
    }

    /** Fertiges JSON (z. B. eine Teilantwort) unveraendert einfuegen. */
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

    /** Komma vor einem weiteren Element derselben Ebene (nicht direkt nach "name":). */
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

    /** String als JSON-Literal mit Anfuehrungszeichen. */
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
