package de.ro.testat.runner;

import java.util.List;
import java.util.Map;

/**
 * Result of a code run as data: the website builds tables from it (web.CodeRunnerJson), the command line
 * prints {@link #text()}. Errors come first in both.
 *
 * @param fehler       syntax error, runtime error or violated calling convention
 * @param syntax       result of parsing, e.g. "keine Fehler (8 Befehle)"
 * @param ablauf       how the run ended; null = not executed (syntax error)
 * @param konvention   result of the calling-convention check; null = not checked
 * @param meldungen    errors and hints, errors first
 * @param quelle       source lines for the messages
 * @param ausgabe      printed text (shortened if very long), may be empty
 * @param rueckgabe    return value (C); null = none
 * @param variablen    variables at the end (C); null = assembly
 * @param register     changed registers (assembly); null = C
 * @param speicher     written words (assembly)
 * @param speicherRest number of written words not contained in {@code speicher}
 * @param schritte     executed instructions (only if requested)
 * @param gekuerzt     more instructions were executed than {@code schritte} contains
 */
public record Report(boolean fehler, String syntax, String ablauf, String konvention, List<Message> meldungen,
                      String[] quelle, String ausgabe, Integer rueckgabe, Map<String, String> variablen,
                      List<Register> register, List<Word> speicher, int speicherRest,
                      List<RiscvMachine.Step> schritte, boolean gekuerzt) {

    /** Changed register, e.g. t0 = x5. */
    public record Register(String name, int nummer, int start, int wert) {
    }

    /** Written word in memory. */
    public record Word(int adresse, int wert) {
    }

    public Report {
        // errors before hints, otherwise in the original order
        meldungen = meldungen.stream().sorted(java.util.Comparator.comparing(Message::art)).toList();
    }

    /** Report for the command line. */
    public String text() {
        StringBuilder sb = new StringBuilder("Syntax: ").append(syntax).append(".\n");
        if (ablauf != null) {
            sb.append("Ablauf: ").append(ablauf).append(".\n");
        }
        if (konvention != null) {
            sb.append("Aufrufkonvention (strenger Modus): ").append(konvention).append(".\n");
        }
        for (Message m : meldungen) {
            sb.append("\n").append(m.format(quelle)).append("\n");
        }
        if (!ausgabe.isEmpty()) {
            sb.append("\nAusgabe:\n").append(einruecken(ausgabe)).append("\n");
        }
        if (rueckgabe != null) {
            sb.append("\nRückgabewert: ").append(rueckgabe).append("\n");
        }
        if (variablen != null) {
            sb.append("\nVariablen am Ende:\n").append(variablen.isEmpty() ? "  (keine)\n" : "");
            variablen.forEach((k, v) -> sb.append("  ").append(CodeRunner.links(k, 10)).append(" = ").append(v).append('\n'));
        }
        if (register != null) {
            sb.append("\nRegister am Ende (nur geänderte):\n").append(register.isEmpty() ? "  (kein Register geändert)\n" : "");
            for (Register r : register) {
                sb.append("  ").append(CodeRunner.links(r.name(), 4)).append(" x")
                        .append(CodeRunner.links(Integer.toString(r.nummer()), 2)).append(" = ").append(zahl(r.wert()))
                        .append(r.nummer() == 2 ? "   Start: 0x" + CodeRunner.hex8(r.start()) : "").append('\n');
            }
        }
        if (!speicher.isEmpty()) {
            sb.append("\nSpeicher (geschriebene Wörter):\n");
            for (Word w : speicher) {
                sb.append("  0x").append(CodeRunner.hex8(w.adresse())).append(" = ").append(zahl(w.wert())).append('\n');
            }
            if (speicherRest > 0) {
                sb.append("  ... (").append(speicherRest).append(" weitere Wörter nicht gezeigt)\n");
            }
        }
        if (!schritte.isEmpty()) {
            sb.append("\nAusgeführte Befehle").append(gekuerzt ? " (die ersten " + schritte.size() + ")" : "").append(":\n");
            for (RiscvMachine.Step s : schritte) {
                sb.append("  ").append(CodeRunner.hex8(s.adresse())).append("  Z.")
                        .append(CodeRunner.links(Integer.toString(s.zeile()), 3)).append(' ')
                        .append(CodeRunner.links(s.befehl(), 28));
                for (RiscvMachine.Change a : s.aenderungen()) {
                    sb.append("  ").append(a.ziel()).append(": ").append(a.alt()).append(" -> ").append(a.neu());
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    /** Decimal and hex in fixed columns. */
    private static String zahl(int v) {
        return CodeRunner.rechts(Integer.toString(v), 11) + "   (0x" + CodeRunner.hex8(v) + ")";
    }

    static String einruecken(String s) {
        return "  " + s.replace("\n", "\n  ");
    }
}
