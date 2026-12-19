package de.ro.testat.exercise.functions;

import de.ro.testat.probelauf.RiscvMaschine;
import de.ro.testat.probelauf.RiscvParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Builds an assembly program line by line: as text (simulator), as LaTeX listing (optionally with RARS
 * addresses) or run. One line = one machine instruction (no pseudo-instructions), so addresses match.
 */
final class AsmText {

    /** One line: directive/label (befehl == null) or instruction with optional comment. */
    record Zeile(String marke, String befehl, String kommentar, boolean markiert) {
    }

    private final List<Zeile> zeilen = new ArrayList<>();

    AsmText raw(String text) {
        zeilen.add(new Zeile(text, null, null, false));
        return this;
    }

    AsmText marke(String name) {
        zeilen.add(new Zeile(name + ":", null, null, false));
        return this;
    }

    AsmText b(String befehl) {
        return b(befehl, null);
    }

    AsmText b(String befehl, String kommentar) {
        zeilen.add(new Zeile(null, befehl, kommentar, false));
        return this;
    }

    /** Instruction marked with (*) in the listing, e.g. for a breakpoint. */
    AsmText markiert(String befehl, String kommentar) {
        zeilen.add(new Zeile(null, befehl, kommentar, true));
        return this;
    }

    /** Appends all lines of t. */
    AsmText anhaengen(AsmText t) {
        zeilen.addAll(t.zeilen);
        return this;
    }

    List<Zeile> zeilen() {
        return zeilen;
    }

    /** Source text; line i (from 1) is zeilen().get(i-1). */
    String text() {
        StringBuilder sb = new StringBuilder();
        for (Zeile z : zeilen) {
            if (z.befehl() == null) {
                sb.append(z.marke());
            } else {
                sb.append("    ").append(z.befehl());
                if (z.kommentar() != null) {
                    sb.append(" ".repeat(Math.max(1, 22 - z.befehl().length()))).append("# ").append(z.kommentar());
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /** Source line (from 1) of the marked line. */
    int markierteZeile() {
        for (int i = 0; i < zeilen.size(); i++) {
            if (zeilen.get(i).markiert()) {
                return i + 1;
            }
        }
        throw new IllegalStateException("keine Zeile markiert");
    }

    /** LaTeX listing; mitAdressen: address before each instruction (from 0x00400000, .text only). */
    String listing(boolean mitAdressen, boolean kommentare) {
        StringBuilder sb = new StringBuilder("\\begin{lstlisting}\n");
        int adr = RiscvParser.TEXT_BASE;
        boolean text = true;
        for (Zeile z : zeilen) {
            if (z.befehl() == null) {
                if (z.marke().trim().equals(".data")) {
                    text = false;
                } else if (z.marke().trim().equals(".text")) {
                    text = true;
                }
                sb.append(mitAdressen ? " ".repeat(10) : "").append(z.marke()).append('\n');
                continue;
            }
            if (mitAdressen && text) {
                sb.append(String.format("%08X  ", adr));
                adr += 4;
            }
            String zeile = "    " + z.befehl();
            String k = kommentare && z.kommentar() != null ? z.kommentar() : null;
            if (z.markiert()) {
                k = "(*)" + (k == null ? "" : " " + k);
            }
            if (k != null) {
                zeile += " ".repeat(Math.max(1, 26 - zeile.length())) + "# " + k;
            }
            sb.append(lst(zeile)).append('\n');
        }
        return sb.append("\\end{lstlisting}\n").toString();
    }

    RiscvParser.Programm programm() {
        RiscvParser.Programm p = RiscvParser.parse(text());
        if (!p.fehlerfrei()) {
            throw new IllegalStateException("Interner Fehler: Musterloesung nicht uebersetzbar: " + p.meldungen() + "\n" + text());
        }
        return p;
    }

    RiscvMaschine.Ergebnis run(Map<Integer, Integer> start) {
        RiscvMaschine.Ergebnis e = RiscvMaschine.run(programm(), 1_000_000, start);
        if (e.abgebrochen()) {
            throw new IllegalStateException("Interner Fehler: Musterloesung bricht ab: " + e.meldungen() + "\n" + text());
        }
        return e;
    }

    /** Text for lstlisting: the template sets escapechar=%, so % in code is written as %\%%. */
    static String lst(String code) {
        return code.replace("%", "%\\%%");
    }

    static int reg(String name) {
        return RiscvParser.register(name);
    }
}
