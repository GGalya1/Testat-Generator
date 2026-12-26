package de.ro.testat.runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Code runner for students: runs own RISC-V assembly or C and shows errors and final values. Nothing is
 * graded.
 *
 * <pre>
 *   java -jar testat-generator-runner.jar loesung.s
 *   java -jar testat-generator.jar ausfuehren loesung.txt --c --schritte
 * </pre>
 */
public final class CodeRunner {

    public enum Language { ASM, C }

    /** Default step limits and trace length for --schritte (also for the website). */
    public static final int MAX_SCHRITTE_ASM = 100_000;
    public static final int MAX_SCHRITTE_C = 1_000_000;
    public static final int SCHRITTE_ANZEIGEN = 300;

    /**
     * Limits for output (printf/ecall) and memory words in the report, so an infinite printf loop does not
     * produce megabytes of text.
     */
    static final int MAX_AUSGABE_ZEICHEN = 20_000;
    static final int MAX_AUSGABE_ZEILEN = 500;
    static final int MAX_SPEICHERWORTE = 256;

    public static final String USAGE = """
            Probelauf (eigenen Code ausführen, ohne Bewertung):
              java -jar testat-generator-runner.jar <datei> [--asm | --c] [--schritte] [--streng] [--max <n>]
              java -jar testat-generator.jar ausfuehren <datei> [...]      (dasselbe im Generator-jar)

              <datei>      .s/.asm = RISC-V-Assembler, .c = C; sonst (z. B. .txt) wird die Sprache erkannt
              --asm, --c   Sprache erzwingen
              --schritte   (nur Assembler) jeden ausgeführten Befehl mit geänderten Registern zeigen
              --streng     (nur Assembler) strenger Modus: zusätzlich die Aufrufkonvention prüfen
                           (sp, ra und s0-s11 erhalten; t0-t6 und a1-a7 nach einem Aufruf nicht weiterverwenden)
              --max <n>    Schrittlimit (Standard 100000 für Assembler, 1000000 für C)
            """;

    private CodeRunner() {
    }

    /** Entry point of the student jar: java -jar testat-generator-runner.jar datei.s */
    public static void main(String[] args) {
        LargeStack.aktivieren(); // deep recursion in the C interpreter
        try {
            System.exit(run(args));
        } catch (IllegalArgumentException e) {
            System.err.println("Fehler: " + e.getMessage());
            System.exit(2);
        } catch (IOException e) {
            System.err.println("Datei kann nicht gelesen werden: " + e.getMessage());
            System.exit(2);
        }
    }

    /** Entry from Main (args without "ausfuehren") and from {@link #main}. Returns the exit code. */
    public static int run(String[] args) throws IOException {
        String datei = null;
        Language sprache = null;
        boolean schritte = false;
        boolean streng = false;
        Integer max = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--asm" -> sprache = Language.ASM;
                case "--c" -> sprache = Language.C;
                case "--schritte" -> schritte = true;
                case "--streng" -> streng = true;
                case "--max" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("--max braucht eine Zahl");
                    }
                    max = Integer.parseInt(args[++i]);
                }
                case "-h", "--help" -> {
                    System.out.print(USAGE);
                    return 0;
                }
                default -> {
                    if (datei != null) {
                        throw new IllegalArgumentException("Unerwartetes Argument: " + args[i]);
                    }
                    datei = args[i];
                }
            }
        }
        if (datei == null) {
            System.out.print(USAGE);
            return 2;
        }
        Path p = Path.of(datei);
        if (!Files.isRegularFile(p)) {
            throw new IllegalArgumentException("Datei nicht gefunden: " + p.toAbsolutePath());
        }
        String quelle;
        try {
            quelle = Files.readString(p, StandardCharsets.UTF_8);
        } catch (java.nio.charset.MalformedInputException e) {
            quelle = Files.readString(p, StandardCharsets.ISO_8859_1); // e.g. saved by an old Windows editor
        }
        if (!quelle.isEmpty() && quelle.charAt(0) == '\uFEFF') {
            quelle = quelle.substring(1);
        }
        boolean erkannt = sprache == null;
        if (sprache == null) {
            sprache = erkenne(p.getFileName().toString(), quelle);
        }
        Report b = sprache == Language.ASM
                ? assembler(quelle, max == null ? MAX_SCHRITTE_ASM : max, schritte ? SCHRITTE_ANZEIGEN : 0, streng)
                : c(quelle, max == null ? MAX_SCHRITTE_C : max);
        System.out.println("=== Probelauf: " + p.getFileName() + " (" + (sprache == Language.ASM ? "RISC-V-Assembler" : "C")
                + (erkannt ? ", erkannt" : "") + ") ===");
        System.out.println();
        System.out.print(b.text());
        return b.fehler() ? 1 : 0;
    }

    /** Language from content only (website, no file name). */
    public static Language erkenneAmInhalt(String quelle) {
        return erkenne("", quelle);
    }

    /**
     * Typical for C, never in assembly: keyword at line start, assignment, ++/--, call at line start.
     * So C with a missing ';' is still recognised as C.
     */
    private static final java.util.regex.Pattern C_ZEILE = java.util.regex.Pattern.compile(
            "^(?:(?:int|void|if|else|while|for|do|return|printf|putchar|puts|break|continue)(?:[\\s(;{]|$)"
            + "|[A-Za-z_]\\w*\\s*(?:\\[[^\\]]*\\]\\s*)?(?:[-+*/%&|^]|<<|>>)?=(?:[^=]|$)"
            + "|[A-Za-z_]\\w*\\s*(?:\\+\\+|--)|(?:\\+\\+|--)[A-Za-z_]"
            + "|[A-Za-z_]\\w*\\s*\\()");

    /** Language by file extension, otherwise by content (see C_ZEILE). */
    static Language erkenne(String name, String quelle) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".s") || n.endsWith(".asm")) {
            return Language.ASM;
        }
        if (n.endsWith(".c") || n.endsWith(".h")) {
            return Language.C;
        }
        if (quelle.contains("/*")) {
            return Language.C; // block comments exist only in C
        }
        for (String z : quelle.split("\n")) {
            String t = z.replaceAll("//.*", "").replaceAll("#.*", "").trim();
            if (t.endsWith(";") || t.contains("{") || t.contains("}") || C_ZEILE.matcher(t).find()) {
                return Language.C;
            }
        }
        return Language.ASM;
    }

    // --- assembly

    public static Report assembler(String quelle, int maxSchritte, int traceMax) {
        return assembler(quelle, maxSchritte, traceMax, false);
    }

    /** Like {@link #assembler(String, int, int)}; streng = also check the calling convention (--streng). */
    public static Report assembler(String quelle, int maxSchritte, int traceMax, boolean streng) {
        String[] zeilen = quelle.replace("\r", "").split("\n", -1);
        RiscvParser.Program prog = RiscvParser.parse(quelle);
        if (!prog.fehlerfrei()) {
            long n = prog.meldungen().stream().filter(m -> m.art() == Message.Kind.FEHLER).count();
            return syntaxfehler(n + " Fehler, das Programm wurde nicht ausgeführt", prog.meldungen(), zeilen);
        }
        RiscvMachine.Result e = streng
                ? RiscvMachine.runMitKonvention(prog, maxSchritte, traceMax)
                : RiscvMachine.run(prog, maxSchritte, traceMax);

        List<Report.Register> register = new ArrayList<>();
        for (int r = 1; r < 32; r++) {
            if (e.ende()[r] != e.start()[r]) {
                register.add(new Report.Register(RiscvParser.ABI[r], r, e.start()[r], e.ende()[r]));
            }
        }
        List<Report.Word> speicher = new ArrayList<>();
        e.geschrieben().forEach((adresse, wert) -> {
            if (speicher.size() < MAX_SPEICHERWORTE) {
                speicher.add(new Report.Word(adresse, wert));
            }
        });
        return new Report(e.abgebrochen() || e.konventionsfehler() > 0,
                "keine Fehler (" + befehle(prog.befehle().size()) + ")",
                start(prog) + e.endeGrund() + ", " + befehle(e.schritte()) + " ausgeführt",
                streng ? konvention(e) : null, verbinden(prog.meldungen(), e.meldungen()), zeilen,
                kuerzen(e.ausgabe()), null, null, register, speicher, e.geschrieben().size() - speicher.size(),
                e.trace(), !e.trace().isEmpty() && e.trace().size() < e.schritte());
    }

    /** Says where the program starts if that is not the first line. */
    private static String start(RiscvParser.Program p) {
        return p.start() == 0 ? "" : "Start bei main, ";
    }

    private static String befehle(int n) {
        return n + (n == 1 ? " Befehl" : " Befehle");
    }

    private static String konvention(RiscvMachine.Result e) {
        if (e.aufrufe() == 0) {
            return "kein Funktionsaufruf (jal/jalr/call mit ra), nichts zu prüfen";
        }
        int n = e.konventionsfehler();
        return e.aufrufe() + (e.aufrufe() == 1 ? " Aufruf" : " Aufrufe") + " geprüft, "
                + (n == 0 ? "keine Verstöße" : n + (n == 1 ? " Verstoß" : " Verstöße"));
    }

    // --- C

    public static Report c(String quelle, int maxSchritte) {
        return c(quelle, maxSchritte, CInterpreter.MAX_TIEFE);
    }

    /** Like {@link #c(String, int)}, with an own recursion limit (website). */
    public static Report c(String quelle, int maxSchritte, int maxTiefe) {
        String[] zeilen = quelle.replace("\r", "").split("\n", -1);
        CParser.Program prog;
        try {
            prog = CParser.parse(quelle);
        } catch (CParser.SyntaxError f) {
            List<Message> m = new ArrayList<>(List.of(f.meldung()));
            if (erkenne("", quelle) == Language.ASM) {
                m.add(Message.hinweis(0, "Der Code sieht nach RISC-V-Assembler aus - ist die richtige Sprache gewählt?"));
            }
            return syntaxfehler("das Programm wurde nicht ausgeführt, nur der erste Fehler wird gezeigt", m, zeilen);
        }
        CChecker.Result pruefung = CChecker.check(prog);
        List<Message> hinweise = new ArrayList<>(prog.hinweise());
        if (!pruefung.errors().isEmpty()) {
            ohneDeklaration(pruefung.undeclared(), hinweise);
            return syntaxfehler(pruefung.errors().size() + " Fehler, das Programm wurde nicht ausgeführt",
                    verbinden(pruefung.errors(), hinweise), zeilen);
        }
        if (prog.funktionen().isEmpty() && prog.oben().stream().allMatch(x -> x instanceof CParser.Empty)) {
            hinweise.add(Message.hinweis(0, "Es gibt keinen Code zum Ausführen (nur Kommentare oder #include?)"));
        }
        CInterpreter.Result e = CInterpreter.run(prog, maxSchritte, maxTiefe);
        // also a name assigned in a function that runs before the global declaration further down
        Set<String> namen = new LinkedHashSet<>(pruefung.undeclared());
        namen.addAll(e.ohneDeklaration());
        ohneDeklaration(namen, hinweise);
        return new Report(e.abgebrochen(), "keine Fehler", e.endeGrund() + ", " + e.schritte() + " Schritte", null,
                verbinden(hinweise, e.meldungen()), zeilen, kuerzen(e.ausgabe()), e.rueckgabe(), e.variablen(),
                null, List.of(), 0, List.of(), false);
    }

    /** Hint for variables created by an assignment, also in branches that are not executed. */
    private static void ohneDeklaration(Set<String> namen, List<Message> hinweise) {
        if (!namen.isEmpty()) {
            hinweise.add(Message.hinweis(0, "Ohne Deklaration verwendet und als int angenommen: " + String.join(", ", namen)));
        }
    }

    private static Report syntaxfehler(String syntax, List<Message> meldungen, String[] zeilen) {
        return new Report(true, syntax, null, null, meldungen, zeilen, "", null, null, null, List.of(), 0, List.of(), false);
    }

    private static List<Message> verbinden(List<Message> a, List<Message> b) {
        List<Message> alle = new ArrayList<>(a);
        alle.addAll(b);
        return alle;
    }

    // columns without String.format widths and %n: same output in the browser (TeaVM)

    /** Pad right with spaces to n characters (like %-ns). */
    static String links(String s, int n) {
        return s.length() >= n ? s : s + " ".repeat(n - s.length());
    }

    /** Pad left with spaces to n characters (like %ns / %nd). */
    static String rechts(String s, int n) {
        return s.length() >= n ? s : " ".repeat(n - s.length()) + s;
    }

    /** 8 hex digits, upper case (like %08X). */
    static String hex8(int v) {
        String h = Integer.toHexString(v).toUpperCase(Locale.ROOT);
        return "0".repeat(8 - h.length()) + h;
    }

    /** Output without the last line break; very long output is truncated. */
    static String kuerzen(String s) {
        String t = s.endsWith("\n") ? s.substring(0, s.length() - 1) : s;
        int ende = Math.min(t.length(), MAX_AUSGABE_ZEICHEN);
        int zeilen = 0;
        for (int i = 0; i < ende; i++) {
            if (t.charAt(i) == '\n' && ++zeilen == MAX_AUSGABE_ZEILEN) {
                ende = i;
                break;
            }
        }
        String kurz = t.substring(0, ende);
        String rest = ende < t.length() ? "\n... (Ausgabe gekürzt: " + t.length() + " Zeichen insgesamt)" : "";
        return kurz + rest;
    }
}
