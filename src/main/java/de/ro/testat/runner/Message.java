package de.ro.testat.runner;

/** Error or hint at a source position (line/column from 1, 0 = unknown). */
public record Message(Kind art, int zeile, int spalte, String text) {

    public enum Kind { FEHLER, HINWEIS }

    public static Message fehler(int zeile, String text) {
        return new Message(Kind.FEHLER, zeile, 0, text);
    }

    public static Message fehler(int zeile, int spalte, String text) {
        return new Message(Kind.FEHLER, zeile, spalte, text);
    }

    public static Message hinweis(int zeile, String text) {
        return new Message(Kind.HINWEIS, zeile, 0, text);
    }

    public static Message hinweis(int zeile, int spalte, String text) {
        return new Message(Kind.HINWEIS, zeile, spalte, text);
    }

    /** Formatted with the source line and (if known) an arrow at the column. */
    public String format(String[] quelle) {
        StringBuilder sb = new StringBuilder();
        sb.append(art == Kind.FEHLER ? "FEHLER" : "Hinweis");
        if (zeile > 0) {
            sb.append(" in Zeile ").append(zeile);
        }
        sb.append(": ").append(text);
        String code = quelltext(quelle);
        if (!code.isEmpty()) {
            sb.append("\n    ").append(code.replace("\n", "\n    "));
        }
        return sb.toString();
    }

    /** Source line and (if the column is known) an arrow below it; empty if there is no line. */
    public String quelltext(String[] quelle) {
        StringBuilder sb = new StringBuilder();
        if (zeile > 0 && zeile <= quelle.length) {
            String roh = quelle[zeile - 1];
            String z = roh.replace("\t", "    ");
            sb.append(z.stripTrailing());
            if (spalte > 0) {
                // spalte counts a tab as one character; it is shown as 4 spaces
                int bis = Math.min(spalte - 1, roh.length());
                int tabs = 0;
                for (int i = 0; i < bis; i++) {
                    if (roh.charAt(i) == '\t') {
                        tabs++;
                    }
                }
                sb.append("\n").append(" ".repeat(Math.max(0, spalte - 1 + 3 * tabs))).append("^");
            }
        }
        return sb.toString();
    }
}
