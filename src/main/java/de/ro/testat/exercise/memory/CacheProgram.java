package de.ro.testat.exercise.memory;

import de.ro.testat.util.JdkRandom;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Selection;
import de.ro.testat.latex.Tex;
import de.ro.testat.runner.RiscvMachine;
import de.ro.testat.runner.RiscvParser;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * "Miss-Rate eines Programms" (like H&amp;H, ch. 8.3): miss rates of a short program on two caches. Step,
 * order, passes and array distance vary, so the result has to be worked out from the addresses. The
 * model's address sequence must equal the accesses recorded by the RISC-V simulator.
 *
 * <p>Sources: [HH21, sec. 8.3], [Hill87], [HS89]. See SOURCES.md.
 */
public final class CacheProgram implements Exercise {

    private final String auswahl;

    public CacheProgram() {
        this("zufall");
    }

    /** @param auswahl "schleife", "array" or "zufall" */
    public CacheProgram(String auswahl) {
        this.auswahl = Selection.variante(auswahl, "cache-prog", "schleife", "array");
    }

    @Override
    public String id() {
        return "cache-prog";
    }

    @Override
    public String describe() {
        return id() + "(" + auswahl + ")";
    }

    @Override
    public List<String> preamble() {
        return List.of("\\usepackage{amsmath}");
    }

    @Override
    public Part generate(Random rng) {
        boolean array = auswahl.equals("array") || (auswahl.equals("zufall") && rng.nextBoolean());
        return array ? array(rng) : schleife(rng);
    }

    // --- variant loop

    private Part schleife(Random rng) {
        boolean capacity = rng.nextBoolean(); // more blocks than the cache has, otherwise conflicts
        for (int versuch = 0; versuch < 5000; versuch++) {
            int n = 3 + rng.nextInt(capacity ? 2 : 4);
            int kapWorte = rng.nextBoolean() ? 8 : 16;
            int blockWorte = capacity ? kapWorte / 4 : rng.nextInt(3) == 0 ? 2 : 1;
            CacheModel a = new CacheModel(4 * kapWorte, 4 * blockWorte, 1);
            CacheModel b = rng.nextInt(4) == 0 ? a.vollAssoziativ() : new CacheModel(4 * kapWorte, 4 * blockWorte, 2);
            int k = capacity ? 5 + rng.nextInt(2) : 2 + rng.nextInt(3);
            // two addresses in the same set of A, the rest random
            Set<Integer> adr = new LinkedHashSet<>();
            int satz = rng.nextInt(a.saetze);
            while (adr.size() < 2) {
                adr.add(a.blockAdresse(rng.nextInt(4), satz) + 4 * rng.nextInt(blockWorte));
            }
            while (adr.size() < k) {
                adr.add(4 * rng.nextInt(kapWorte * 4));
            }
            List<Integer> lade = new ArrayList<>(adr);
            JdkRandom.mischen(lade, rng);
            List<Integer> folge = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                folge.addAll(lade);
            }
            int ma = a.misses(folge);
            int mb = b.misses(folge);
            List<CacheModel.MissKind> arten = CacheModel.klassifiziere(a, folge);
            if (capacity ? !arten.contains(CacheModel.MissKind.CAPACITY) || mb == ma
                    : !arten.contains(CacheModel.MissKind.CONFLICT) || mb >= ma) {
                continue;
            }
            // program and check with the simulator
            StringBuilder p = new StringBuilder();
            p.append("      addi s0, zero, ").append(n).append('\n');
            p.append("loop: beq  s0, zero, done\n");
            for (int i = 0; i < lade.size(); i++) {
                p.append("      lw   s").append(i + 1).append(", ").append(Tex.hex(lade.get(i))).append("(zero)\n");
            }
            p.append("      addi s0, s0, -1\n");
            p.append("      j    loop\n");
            p.append("done:\n");
            vergleiche(p + "      addi a7, zero, 10\n      ecall\n", folge);
            return schleifeText(p.toString(), n, lade, folge, a, b, ma, mb, arten);
        }
        throw new IllegalStateException("cache-prog: keine geeignete Schleife gefunden");
    }

    private Part schleifeText(String prog, int n, List<Integer> lade, List<Integer> folge, CacheModel a, CacheModel b,
                              int ma, int mb, List<CacheModel.MissKind> arten) {
        StringBuilder t = new StringBuilder();
        t.append("Das folgende Programm läuft auf einem Prozessor mit Daten-Cache. Betrachten Sie nur die Datenzugriffe "
                + "(\\texttt{lw}); der Cache ist anfangs leer, Ersetzung LRU.\n");
        t.append("\\begin{lstlisting}[language={[RISC-V]Assembler}]\n").append(prog).append("\\end{lstlisting}\n");
        t.append("\\begin{enumerate}[label=\\alph*)]\n");
        t.append("\\item Wie hoch ist die Miss-Rate mit Cache A: ").append(a.beschreibung()).append("?\n");
        t.append("\\item Wie hoch ist die Miss-Rate mit Cache B: ").append(b.beschreibung()).append("?\n");
        t.append("\\item Wie viele der Misses in Cache A sind Compulsory-, Capacity- und Conflict-Misses?\n");
        t.append("\\end{enumerate}\n");

        StringBuilder l = new StringBuilder();
        l.append("Pro Durchlauf ").append(lade.size()).append(" Ladebefehle, insgesamt $").append(n).append(" \\cdot ")
                .append(lade.size()).append(" = ").append(folge.size()).append("$ Zugriffe.\n");
        l.append("\\begin{enumerate}[label=\\alph*)]\n");
        l.append("\\item Cache A (").append(a.saetze).append(" Sets):\n").append(matrix(a, lade, n));
        l.append("Miss-Rate ").append(MemTex.rate(ma, folge.size())).append(".\n");
        l.append("\\item Cache B (").append(b.saetze).append(b.saetze == 1 ? " Set" : " Sets").append(", ")
                .append(b.wege).append(" Ways):\n").append(matrix(b, lade, n));
        l.append("Miss-Rate ").append(MemTex.rate(mb, folge.size())).append(".\n");
        l.append("\\item ").append(einteilung(arten)).append("\n");
        l.append("\\end{enumerate}\n");
        String frage = "Schleife n=" + n + " lw " + lade.stream().map(Tex::hex).toList() + ", A: " + a.organisation() + " "
                + a.kapazitaet / 4 + " W/" + a.worteProBlock() + " W, B: " + b.organisation();
        String antwort = "A " + ma + "/" + folge.size() + ", B " + mb + "/" + folge.size() + ", " + einteilungKurz(arten);
        return new Part("Miss-Rate einer Schleife", t.toString(), l.toString(), frage, antwort);
    }

    /** Table load address x iteration with H/M, plus set and tag. */
    private static String matrix(CacheModel leer, List<Integer> lade, int n) {
        CacheModel c = leer.leer();
        String[][] hm = new String[lade.size()][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < lade.size(); j++) {
                hm[j][i] = c.lesen(lade.get(j)).hit() ? "H" : "\\textbf{M}";
            }
        }
        List<String> kopf = new ArrayList<>(List.of("Adresse", "Set", "Tag"));
        for (int i = 1; i <= n; i++) {
            kopf.add(i + ".");
        }
        List<List<String>> zeilen = new ArrayList<>();
        for (int j = 0; j < lade.size(); j++) {
            List<String> z = new ArrayList<>(List.of("\\texttt{" + Tex.hex(lade.get(j)) + "}",
                    Integer.toString(c.satz(lade.get(j))), "\\texttt{" + Tex.hex(c.tag(lade.get(j))) + "}"));
            z.addAll(List.of(hm[j]));
            zeilen.add(z);
        }
        return MemTex.tabelle("|c|c|c|" + "c|".repeat(n), kopf, zeilen, false);
    }

    // --- variant array

    /** Order of the two accesses in s = s + ... */
    enum Order {
        A_FIRST, B_FIRST,
        /** b backwards: b[n - 1 - i] */
        B_REVERSED
    }

    /** for (r &lt; passes) for (i = 0; i &lt; n; i += step) s = s + a[i] + b[i], with b distance bytes after a. */
    record ArrayLoop(int n, int step, int passes, Order order, int distance) {

        int indexB(int i) {
            return order == Order.B_REVERSED ? n - 1 - i : i;
        }

        List<Integer> addresses(int baseA) {
            List<Integer> out = new ArrayList<>();
            for (int r = 0; r < passes; r++) {
                for (int i = 0; i < n; i += step) {
                    int a = baseA + 4 * i;
                    int b = baseA + distance + 4 * indexB(i);
                    out.add(order == Order.B_FIRST ? b : a);
                    out.add(order == Order.B_FIRST ? a : b);
                }
            }
            return out;
        }

        String textB() {
            return order == Order.B_REVERSED ? "b[" + (n - 1) + " - i]" : "b[i]";
        }

        /** Terms in the order of the accesses. */
        List<String> terms() {
            return order == Order.B_FIRST ? List.of("b[i]", "a[i]") : List.of("a[i]", textB());
        }

        String cCode() {
            String in = passes > 1 ? "    " : "";
            return "int s = 0;\n"
                    + (passes > 1 ? "for (int r = 0; r < " + passes + "; r++)\n" : "")
                    + in + "for (int i = 0; i < " + n + "; i" + (step == 1 ? "++" : " += " + step) + ")\n"
                    + in + "    s = s + " + String.join(" + ", terms()) + ";\n";
        }

        /** The same accesses in RISC-V, for the check with the simulator. */
        String assembler() {
            String loadA = "    slli t4, t2, 2\n    add  t5, t0, t4\n    lw   t6, 0(t5)\n    add  s0, s0, t6\n";
            String loadB = (order == Order.B_REVERSED ? "    addi t4, t3, -1\n    sub  t4, t4, t2\n    slli t4, t4, 2\n"
                    : "    slli t4, t2, 2\n") + "    add  t5, t1, t4\n    lw   t6, 0(t5)\n    add  s0, s0, t6\n";
            return ".data\na: .space " + 4 * n + "\n"
                    + (distance > 4 * n ? "   .space " + (distance - 4 * n) + "\n" : "")
                    + "b: .space " + 4 * n + "\n.text\n    la   t0, a\n    la   t1, b\n    addi t3, zero, " + n
                    + "\n    addi s0, zero, 0\n    addi s1, zero, " + passes + "\nL0: beq  s1, zero, L3\n    addi t2, zero, 0\n"
                    + "L1: bge  t2, t3, L2\n" + (order == Order.B_FIRST ? loadB + loadA : loadA + loadB)
                    + "    addi t2, t2, " + step + "\n    jal  zero, L1\nL2: addi s1, s1, -1\n    jal  zero, L0\nL3:\n";
        }
    }

    private Part array(Random rng) {
        int basisA = RiscvParser.DATA_BASE;
        boolean capacity = rng.nextInt(3) == 0; // two passes over more data than fits
        for (int attempt = 0; attempt < 5000; attempt++) {
            int kapWorte = capacity ? 8 : List.of(8, 16, 32).get(rng.nextInt(3));
            // blocks of at least 2 words: with 1 word every access would be a compulsory miss
            int blockWorte = kapWorte == 8 ? 2 + 2 * rng.nextInt(2) : 2 << rng.nextInt(3);
            int kapBytes = 4 * kapWorte;
            int n = List.of(8, 12, 16).get(rng.nextInt(3));
            // b starts at any block of the cache: same set as a, neighbouring set or far away
            int abstand = (4 * n + kapBytes - 1) / kapBytes * kapBytes + rng.nextInt(kapWorte / blockWorte) * 4 * blockWorte;
            Order order = Order.values()[rng.nextInt(Order.values().length)];
            ArrayLoop loop = new ArrayLoop(n, 1 + rng.nextInt(3), capacity ? 2 : 1 + rng.nextInt(2), order, abstand);
            List<Integer> folge = loop.addresses(basisA);
            CacheModel a = new CacheModel(kapBytes, 4 * blockWorte, 1);
            CacheModel b = rng.nextInt(3) == 0 ? a.vollAssoziativ() : new CacheModel(kapBytes, 4 * blockWorte, 2);
            List<CacheModel.MissKind> arten = CacheModel.klassifiziere(a, folge);
            if (folge.size() < 12 || folge.size() > 32 || a.misses(folge) == b.misses(folge)
                    || !arten.contains(capacity ? CacheModel.MissKind.CAPACITY : CacheModel.MissKind.CONFLICT)) {
                continue;
            }
            // most sequences miss every time in A; keep only some of them, or "100 %" would be a good guess
            if (a.misses(folge) == folge.size() && rng.nextInt(8) > 0) {
                continue;
            }
            RiscvParser.Program prog = vergleiche(loop.assembler(), folge);
            if (prog.marken().get("b") != basisA + abstand || prog.marken().get("a") != basisA) {
                throw new IllegalStateException("Interner Fehler: Array-Adressen");
            }
            return arrayText(loop, folge, a, b, arten);
        }
        throw new IllegalStateException("cache-prog: keine geeignete Array-Schleife gefunden");
    }

    private Part arrayText(ArrayLoop loop, List<Integer> folge, CacheModel a, CacheModel b, List<CacheModel.MissKind> arten) {
        int basisA = RiscvParser.DATA_BASE;
        int basisB = basisA + loop.distance();
        int ma = a.misses(folge);
        int mb = b.misses(folge);
        StringBuilder t = new StringBuilder();
        t.append("Gegeben ist folgender C-Code:\n");
        t.append("\\begin{lstlisting}[language=C]\n")
                .append("int a[").append(loop.n()).append("];   // a[0] liegt bei ").append(Tex.hex8(basisA)).append('\n')
                .append("int b[").append(loop.n()).append("];   // b[0] liegt bei ").append(Tex.hex8(basisB)).append('\n')
                .append(loop.cCode()).append("\\end{lstlisting}\n");
        t.append("Nur die Zugriffe auf die Arrays gehen über den Daten-Cache, und zwar in der Reihenfolge \\texttt{")
                .append(loop.terms().get(0)).append("}, \\texttt{").append(loop.terms().get(1))
                .append("}; alle anderen Variablen liegen in Registern. Der Cache ist anfangs leer, Ersetzung LRU.\n");
        t.append("\\begin{enumerate}[label=\\alph*)]\n");
        t.append("\\item Wie hoch ist die Miss-Rate mit Cache A: ").append(a.beschreibung()).append("?\n");
        t.append("\\item Wie hoch ist die Miss-Rate mit Cache B: ").append(b.beschreibung()).append("?\n");
        t.append("\\item Wie viele der Misses in Cache A sind Compulsory-, Capacity- und Conflict-Misses?\n");
        t.append("\\end{enumerate}\n");

        StringBuilder l = new StringBuilder();
        int proDurchlauf = folge.size() / 2 / loop.passes();
        l.append("Zugriffe: $2 \\cdot ").append(proDurchlauf).append(loop.passes() > 1 ? " \\cdot " + loop.passes() : "").append(" = ")
                .append(folge.size()).append("$. Ein Block hat ").append(a.worteProBlock()).append(" Wörter, also gehören je ")
                .append(a.worteProBlock()).append(" aufeinanderfolgende Elemente zusammen. In den Tabellen: H = Hit, "
                        + "\\textbf{M} = Miss, hochgestellt das Set.\n");
        l.append("\\begin{enumerate}[label=\\alph*)]\n");
        l.append("\\item Cache A (").append(a.saetze).append(" Sets):\n").append(arrayTable(loop, a, folge));
        l.append("Miss-Rate ").append(MemTex.rate(ma, folge.size())).append(".\n");
        l.append("\\item Cache B (").append(b.saetze).append(b.saetze == 1 ? " Set, " : " Sets, ").append(b.wege).append(" Ways):\n")
                .append(arrayTable(loop, b, folge));
        l.append("Miss-Rate ").append(MemTex.rate(mb, folge.size())).append(".\n");
        l.append("\\item ").append(einteilung(arten)).append("\n");
        l.append("\\end{enumerate}\n");
        String frage = "Array n=" + loop.n() + ", Schritt " + loop.step() + ", " + loop.passes() + "x, " + String.join("+", loop.terms())
                + ", a@" + Tex.hex8(basisA) + " b@" + Tex.hex8(basisB) + ", Cache " + a.kapazitaet / 4
                + " W, Block " + a.worteProBlock() + " W, B: " + b.organisation();
        String antwort = "A " + ma + "/" + folge.size() + ", B " + mb + "/" + folge.size() + ", " + einteilungKurz(arten);
        return new Part("Miss-Rate einer Array-Schleife", t.toString(), l.toString(), frage, antwort);
    }

    /** One column per iteration, one row per access; H/M with the set as superscript. */
    private static String arrayTable(ArrayLoop loop, CacheModel empty, List<Integer> folge) {
        CacheModel c = empty.leer();
        int columns = folge.size() / 2 / loop.passes();
        List<String> head = new ArrayList<>(List.of(loop.passes() > 1 ? "r, i" : "i"));
        for (int i = 0; i < loop.n(); i += loop.step()) {
            head.add(Integer.toString(i));
        }
        List<List<String>> rows = new ArrayList<>();
        int pos = 0;
        for (int r = 0; r < loop.passes(); r++) {
            List<List<String>> pair = new ArrayList<>();
            for (String term : loop.terms()) {
                pair.add(new ArrayList<>(List.of((loop.passes() > 1 ? r + ", " : "") + "\\texttt{" + term + "}")));
            }
            for (int i = 0; i < columns; i++) {
                for (List<String> row : pair) {
                    CacheModel.Access x = c.lesen(folge.get(pos++));
                    row.add((x.hit() ? "H" : "\\textbf{M}") + "$^{" + x.satz() + "}$");
                }
            }
            rows.addAll(pair);
        }
        return "{\\small\\setlength{\\tabcolsep}{3pt}\n" + MemTex.tabelle("|l|" + "c|".repeat(columns), head, rows, false) + "}\n";
    }

    // --- shared

    /** Assemble and run the program and compare its memory accesses with the model sequence. */
    private static RiscvParser.Program vergleiche(String quelle, List<Integer> folge) {
        RiscvParser.Program p = RiscvParser.parse(quelle);
        if (!p.fehlerfrei()) {
            throw new IllegalStateException("Interner Fehler: Programm nicht übersetzbar: " + p.meldungen() + "\n" + quelle);
        }
        List<int[]> z = RiscvMachine.speicherzugriffe(p, 100_000);
        if (z.size() != folge.size()) {
            throw new IllegalStateException("Interner Fehler: " + z.size() + " Zugriffe statt " + folge.size());
        }
        for (int i = 0; i < z.size(); i++) {
            if (z.get(i)[0] != folge.get(i) || z.get(i)[1] != 0) {
                throw new IllegalStateException("Interner Fehler: Zugriff " + (i + 1) + " weicht ab");
            }
        }
        return p;
    }

    private static String einteilung(List<CacheModel.MissKind> arten) {
        long c = arten.stream().filter(x -> x == CacheModel.MissKind.COMPULSORY).count();
        long k = arten.stream().filter(x -> x == CacheModel.MissKind.CAPACITY).count();
        long f = arten.stream().filter(x -> x == CacheModel.MissKind.CONFLICT).count();
        return c + " Compulsory (erster Zugriff auf einen Block), " + k + " Capacity, " + f + " Conflict. "
                + (f > 0 ? "Die Conflict-Misses verschwinden in einem gleich großen vollassoziativen Cache. " : "")
                + (k > 0 ? "Bei den Capacity-Misses hätte auch ein gleich großer vollassoziativer Cache den Block nicht mehr: Seit dem letzten Zugriff darauf wurden "
                + "mindestens so viele andere Blöcke benutzt, wie in den Cache passen." : "");
    }

    private static String einteilungKurz(List<CacheModel.MissKind> arten) {
        return "comp/cap/conf=" + arten.stream().filter(x -> x == CacheModel.MissKind.COMPULSORY).count() + "/"
                + arten.stream().filter(x -> x == CacheModel.MissKind.CAPACITY).count() + "/"
                + arten.stream().filter(x -> x == CacheModel.MissKind.CONFLICT).count();
    }
}
