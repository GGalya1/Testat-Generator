package de.ro.testat.runner;

/**
 * Characters that come along when code is copied from a PDF, Word or slides. They look right on the screen, so a message
 * that only shows them does not help. Used by both parsers.
 */
final class PastedCharacters {

    private PastedCharacters() {
    }

    /** Looks like a space: non-breaking, thin, invisible. */
    static boolean isSpace(char c) {
        return c == '\u00A0' || c == '\u2007' || c == '\u202F' || c == '\u2009' || c == '\u200A' || c == '\u2002'
                || c == '\u2003' || c == '\u200B' || c == '\u2060' || c == '\uFEFF' || c == '\u3000';
    }

    /** The character that was meant: '"', '\'' or '-'; otherwise c. */
    static char meant(char c) {
        if ("\u201C\u201D\u201E\u201F\u00AB\u00BB\u2033".indexOf(c) >= 0) {
            return '"';
        }
        if ("\u2018\u2019\u201A\u201B\u2032\u00B4\u0060".indexOf(c) >= 0) {
            return '\'';
        }
        return "\u2010\u2011\u2013\u2014\u2212".indexOf(c) >= 0 ? '-' : c;
    }

    /** Explanation if {@link #meant} is another character, otherwise null. */
    static String explain(char c) {
        char meant = meant(c);
        if (meant == c) {
            return null;
        }
        return switch (meant) {
            case '"' -> "Typografisches Anführungszeichen '" + c + "' (aus PDF/Word kopiert?) - für Zeichenketten nur \"";
            case '\'' -> "Typografisches Hochkomma '" + c + "' (aus PDF/Word kopiert?) - für Zeichen nur '";
            default -> "Strich '" + c + "' ist kein Minus (aus PDF/Word kopiert?) - bitte '-' verwenden";
        };
    }
}
