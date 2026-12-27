package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.Exercise;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * "Rechenleistung und kritischer Pfad" (single-cycle processor). Tc is determined over ALL instruction
 * classes of the processor, not only those in the program. Half of the exercises use a reduced processor
 * without lw, so that the critical path has to be found by comparing. Paths and Tc formula as in the lecture; decoder
 * and extend unit are not on any longest path and therefore not in the table.
 *
 * <p>Sources: [HH21, ch. 7], [PH20, ch. 4]. See SOURCES.md.
 */
public final class SingleCycleTiming implements Exercise {

    /** Component with name, symbol and range of the random delay (ps, multiples of 5). */
    enum Comp {
        PCQ("Register clk-to-Q", "t_\\mathrm{pcq}", 30, 50),
        SETUP("Register Setup (auch Datenspeicher)", "t_\\mathrm{setup}", 40, 60),
        MUX("Multiplexer", "t_\\mathrm{mux}", 20, 40),
        ANDOR("AND-OR-Gatter", "t_\\mathrm{AND\\mbox{-}OR}", 15, 30),
        ALU("ALU", "t_\\mathrm{ALU}", 100, 160),
        MEM("Instruktions-/Datenspeicher lesen", "t_\\mathrm{mem}", 150, 250),
        RF("Registerfeld lesen", "t_\\mathrm{RFread}", 80, 120),
        RFSETUP("Registerfeld Setup", "t_\\mathrm{RFsetup}", 50, 70);

        final String name;
        final String sym;
        final int lo;
        final int hi;

        Comp(String name, String sym, int lo, int hi) {
            this.name = name;
            this.sym = sym;
            this.lo = lo;
            this.hi = hi;
        }
    }

    /** One element on a path; ort says which one it is (the processor has several multiplexers and memories). */
    record Hop(Comp comp, String ort) {
    }

    private static final Hop PC = new Hop(Comp.PCQ, "PC (clk-to-Q)");
    private static final Hop FETCH = new Hop(Comp.MEM, "Instruktionsspeicher");
    private static final Hop READ = new Hop(Comp.RF, "Registerfeld lesen");
    private static final Hop SRC_B = new Hop(Comp.MUX, "Multiplexer vor der ALU");
    private static final Hop ALU = new Hop(Comp.ALU, "ALU");
    private static final Hop LOAD = new Hop(Comp.MEM, "Datenspeicher");
    private static final Hop RESULT = new Hop(Comp.MUX, "Ergebnis-Multiplexer");
    private static final Hop WRITE = new Hop(Comp.RFSETUP, "Registerfeld Setup");

    private static final String IMMEDIATE = "Der längste Pfad führt über rs1. Der Multiplexer vor der ALU liegt nicht darauf: "
            + "Durch ihn läuft nur der Direktwert, und der ist früher da als der Wert aus dem Registerfeld.";

    /**
     * Instruction class with its longest path through the single-cycle processor of the lecture. The
     * immediate goes through decoder, extend unit and the multiplexer in front of the ALU while the
     * register file is read; as in the lecture that is the faster way, so only rs2 brings this multiplexer
     * into the path.
     */
    enum Kind {
        R("R-Typ (\\texttt{add}, \\dots)",
                "Der längste Pfad führt über rs2, also durch den Multiplexer vor der ALU.",
                PC, FETCH, READ, SRC_B, ALU, RESULT, WRITE),
        I("I-Typ (\\texttt{addi}, \\dots)", IMMEDIATE, PC, FETCH, READ, ALU, RESULT, WRITE),
        LW("\\texttt{lw}", IMMEDIATE, PC, FETCH, READ, ALU, LOAD, RESULT, WRITE),
        SW("\\texttt{sw}", IMMEDIATE + " \\texttt{sw} schreibt kein Register, der Ergebnis-Multiplexer zählt also nicht mit.",
                PC, FETCH, READ, ALU, new Hop(Comp.SETUP, "Datenspeicher Setup")),
        BEQ("\\texttt{beq}", "Das Zero-Signal der ALU wählt über AND-OR-Gatter und Multiplexer den nächsten PC.",
                PC, FETCH, READ, SRC_B, ALU, new Hop(Comp.ANDOR, "AND-OR-Gatter"),
                new Hop(Comp.MUX, "Multiplexer vor dem PC"), new Hop(Comp.SETUP, "PC Setup"));

        final String label;
        final String grund;
        final List<Hop> path;

        Kind(String label, String grund, Hop... path) {
            this.label = label;
            this.grund = grund;
            this.path = List.of(path);
        }

        int delay(Map<Comp, Integer> d) {
            return path.stream().mapToInt(h -> d.get(h.comp())).sum();
        }
    }

    /** Processor variants: the whole one from the lecture or without lw. */
    static final List<Kind> FULL = List.of(Kind.values());
    static final List<List<Kind>> REDUCED = List.of(List.of(Kind.R, Kind.I, Kind.SW, Kind.BEQ), List.of(Kind.R, Kind.I, Kind.BEQ),
            List.of(Kind.I, Kind.SW, Kind.BEQ), List.of(Kind.R, Kind.I, Kind.SW), List.of(Kind.I, Kind.SW));

    private static final String[] REGS = {"t0", "t1", "t2", "t3", "t4", "t5", "s0", "s1", "a0", "a1"};
    // only what the ALU of the lecture can do: no xor, no shifts
    private static final String[] ALU_OPS = {"add", "sub", "and", "or", "slt"};
    private static final String[] IMM_OPS = {"addi", "andi", "ori"};

    record Line(String text, Kind kind) {
    }

    @Override
    public String id() {
        return "eintakt";
    }

    @Override
    public List<String> preamble() {
        return List.of("\\usepackage{amsmath}");
    }

    @Override
    public Part generate(Random rng) {
        List<Kind> kinds = rng.nextBoolean() ? FULL : REDUCED.get(rng.nextInt(REDUCED.size()));
        Map<Comp, Integer> d = delays(rng);
        while (critical(kinds, d) == null) {
            d = delays(rng);
        }
        List<Line> prog = program(rng, kinds);
        Line asked = prog.get(rng.nextInt(prog.size()));

        Kind crit = critical(kinds, d);
        int tc = crit.delay(d);
        int n = prog.size();
        boolean critInProgram = prog.stream().anyMatch(l -> l.kind() == crit);

        // --- exercise
        StringBuilder a = new StringBuilder();
        if (kinds == FULL) {
            a.append("Gegeben sei folgendes RISC-V-Programm, das auf dem Ein-Takt-Prozessor aus der Vorlesung ausgeführt wird:\n");
        } else {
            a.append("Eine vereinfachte Fassung des Ein-Takt-Prozessors aus der Vorlesung unterstützt nur noch diese Befehle: ")
                    .append(kinds.stream().map(k -> k.label).collect(Collectors.joining(", ")))
                    .append(". Der Datenpfad ist sonst unverändert. Darauf wird folgendes RISC-V-Programm ausgeführt:\n");
        }
        a.append("\\begin{lstlisting}\n")
                .append(prog.stream().map(Line::text).collect(Collectors.joining("\n")))
                .append("\n\\end{lstlisting}\n");
        a.append("Verwenden Sie die folgenden Verzögerungszeiten:\n");
        a.append(delayTable(d));
        a.append("Decoder und Extend-Einheit sind so schnell, dass sie auf keinem längsten Pfad liegen.\n");
        a.append("\\begin{enumerate}[label=\\alph*)]\n");
        a.append("\\item Wie viele Taktzyklen benötigt die Ausführung auf dem Ein-Takt-Prozessor?\n");
        a.append("\\item Welche Komponenten liegen auf dem längsten Pfad der Instruktion \\texttt{").append(asked.text())
                .append("}? Wie lange dauert sie?\n");
        a.append("\\item Bestimmen Sie die Taktperiode $T_c$ des Ein-Takt-Prozessors.\n");
        a.append("\\item Berechnen Sie die Gesamtausführungszeit des Programms in Pikosekunden (ps).\n");
        a.append("\\end{enumerate}\n");

        // --- solution
        StringBuilder l = new StringBuilder();
        l.append("\\begin{enumerate}[label=\\alph*)]\n");
        l.append("\\item ").append(n).append(" Takte: Der Ein-Takt-Prozessor führt genau eine Instruktion pro Takt aus.\n");
        l.append("\\item \\texttt{").append(asked.text()).append("} (").append(asked.kind().label).append("): ")
                .append(pathText(asked.kind(), d)).append("\\\\\n").append(asked.kind().grund).append("\n");
        l.append("\\item Die Befehlsklassen im Vergleich:\\\\[4pt]\n").append(kindTable(kinds, d, crit));
        l.append("\\\\[4pt]$T_c = ").append(tc).append("$\\,ps, festgelegt durch ").append(crit.label)
                .append(": Der Takt muss für \\emph{jede} Instruktion reichen, die der Prozessor ausführen kann")
                .append(crit == Kind.LW ? ", und " + crit.label + " greift zweimal auf den Speicher zu (Befehl holen und Daten lesen)."
                        : ". Ohne \\texttt{lw} liegt kein lesender Zugriff auf den Datenspeicher "
                        + "mehr auf dem längsten Pfad.");
        if (!critInProgram) {
            l.append(" \\textbf{Achtung:} ").append(crit.label)
                    .append(" kommt im Programm nicht vor -- $T_c$ ist trotzdem dieser Wert, nicht die längste Instruktion des Programms.");
        }
        l.append("\n");
        l.append("\\item $").append(n).append(" \\cdot ").append(tc).append("\\,\\mathrm{ps} = ").append(n * tc).append("\\,\\mathrm{ps}$\n");
        l.append("\\end{enumerate}\n");

        String frage = prog.stream().map(Line::text).collect(Collectors.joining("; ")) + " | Pfad: " + asked.text()
                + (kinds == FULL ? "" : " | nur " + kinds.stream().map(k -> k.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
        String antwort = n + " Takte, Tc=" + tc + "ps (" + crit.name().toLowerCase(Locale.ROOT) + "), Gesamt=" + (n * tc) + "ps";
        return new Part("Rechenleistung und kritischer Pfad", a.toString(), l.toString(), frage, antwort);
    }

    private static Map<Comp, Integer> delays(Random rng) {
        Map<Comp, Integer> d = new EnumMap<>(Comp.class);
        for (Comp c : Comp.values()) {
            d.put(c, c.lo + 5 * rng.nextInt((c.hi - c.lo) / 5 + 1));
        }
        return d;
    }

    /** Slowest class, or null if two are equally slow. */
    static Kind critical(List<Kind> kinds, Map<Comp, Integer> d) {
        Kind best = null;
        boolean unique = true;
        for (Kind k : kinds) {
            int diff = best == null ? 1 : k.delay(d) - best.delay(d);
            if (diff > 0) {
                best = k;
                unique = true;
            } else if (diff == 0) {
                unique = false;
            }
        }
        return unique ? best : null;
    }

    /**
     * 3-5 supported instructions; about 40 % without lw even if there is one, to show that Tc does not
     * depend on the program. beq never occurs because there are no labels.
     */
    static List<Line> program(Random rng, List<Kind> kinds) {
        int n = 3 + rng.nextInt(3);
        boolean withLoad = kinds.contains(Kind.LW) && rng.nextInt(10) < 6;
        List<Line> out = new ArrayList<>();
        int loadAt = withLoad ? rng.nextInt(n) : -1;
        for (int i = 0; i < n; i++) {
            String rd = REGS[rng.nextInt(REGS.length)];
            String r1 = REGS[rng.nextInt(REGS.length)];
            String r2 = REGS[rng.nextInt(REGS.length)];
            if (i == loadAt) {
                out.add(new Line("lw " + rd + ", " + 4 * rng.nextInt(8) + "(" + r1 + ")", Kind.LW));
                continue;
            }
            int k = rng.nextInt(10);
            while (k < 4 && !kinds.contains(Kind.R) || k >= 8 && !kinds.contains(Kind.SW)) {
                k = rng.nextInt(10);
            }
            if (k < 4) {
                out.add(new Line(ALU_OPS[rng.nextInt(ALU_OPS.length)] + " " + rd + ", " + r1 + ", " + r2, Kind.R));
            } else if (k < 8) {
                String op = IMM_OPS[rng.nextInt(IMM_OPS.length)];
                out.add(new Line(op + " " + rd + ", " + r1 + ", " + (1 + rng.nextInt(60)), Kind.I));
            } else {
                out.add(new Line("sw " + rd + ", " + 4 * rng.nextInt(8) + "(" + r1 + ")", Kind.SW));
            }
        }
        return out;
    }

    private static String delayTable(Map<Comp, Integer> d) {
        StringBuilder sb = new StringBuilder("\\begin{center}\\begin{tabular}{llr}\n\\hline\n");
        sb.append("\\textbf{Element} & \\textbf{Symbol} & \\textbf{Verzögerung (ps)} \\\\\n\\hline\n");
        for (Comp c : Comp.values()) {
            sb.append(c.name).append(" & $").append(c.sym).append("$ & ").append(d.get(c)).append(" \\\\\n");
        }
        return sb.append("\\hline\n\\end{tabular}\\end{center}\n").toString();
    }

    static String pathText(Kind k, Map<Comp, Integer> d) {
        String names = k.path.stream().map(Hop::ort).collect(Collectors.joining(" $\\rightarrow$ "));
        String syms = k.path.stream().map(h -> h.comp().sym).collect(Collectors.joining(" + "));
        String nums = k.path.stream().map(h -> Integer.toString(d.get(h.comp()))).collect(Collectors.joining(" + "));
        return names + ":\\\\ $" + syms + " = " + nums + " = " + k.delay(d) + "\\,\\mathrm{ps}$";
    }

    private static String kindTable(List<Kind> kinds, Map<Comp, Integer> d, Kind crit) {
        StringBuilder sb = new StringBuilder("\\begin{tabular}{lp{10.5cm}r}\n\\hline\n");
        sb.append("\\textbf{Klasse} & \\textbf{Pfad} & \\textbf{ps} \\\\\n\\hline\n");
        for (Kind k : kinds) {
            String path = k.path.stream().map(h -> "$" + h.comp().sym + "$").collect(Collectors.joining(" + "));
            String sum = Integer.toString(k.delay(d));
            sb.append(k.label).append(" & ").append(path).append(" & ")
                    .append(k == crit ? "\\textbf{" + sum + "}" : sum).append(" \\\\\n");
        }
        return sb.append("\\hline\n\\end{tabular}").toString();
    }
}
