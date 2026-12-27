package de.ro.testat.exercise.functions;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.latex.Tex;
import de.ro.testat.runner.RiscvMachine;
import de.ro.testat.runner.RiscvParser;
import de.ro.testat.util.JdkRandom;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * "Stack nachvollziehen": sp and stack contents when the base case is reached for the first time. Function,
 * saved values and their order in the frame are random, so the code has to be read. Values come from the
 * simulator (breakpoint) and are checked against the expected frames.
 *
 * <p>Sources: [HH21, ch. 6], [RARS]. See SOURCES.md.
 */
public final class StackTrace implements Exercise {

    static final List<Integer> SP_START = List.of(0x7FFF_EFFC, 0x7FFF_F000, 0x0001_0000, 0x0000_2000);

    /** One word on the stack. */
    record Entry(int adresse, int wert, String bedeutung) {
    }

    @Override
    public String id() {
        return "stack";
    }

    @Override
    public Part generate(Random rng) {
        ComposedRecursion f = ComposedRecursion.forStack(rng);
        List<String> frame = new ArrayList<>(f.frame());
        JdkRandom.mischen(frame, rng);
        int sp0 = SP_START.get(rng.nextInt(SP_START.size()));
        int[] s = {10 + rng.nextInt(90), 10 + rng.nextInt(90)}; // s0, s1 of main
        AsmText prog = program(f, frame);
        RiscvParser.Program p = prog.programm();
        Map<Integer, Integer> start = new HashMap<>();
        start.put(2, sp0);
        for (int i = 0; i < f.saved().size(); i++) {
            start.put(AsmText.reg("s" + i), s[i]);
        }

        int halt = p.befehlInZeile(prog.markierteZeile());
        RiscvMachine.Result bei = RiscvMachine.runBis(p, 100_000, start, halt, 1);
        RiscvMachine.Result ende = RiscvMachine.run(p, 100_000, start);
        if (!"Haltepunkt".equals(bei.endeGrund()) || ende.abgebrochen()) {
            throw new IllegalStateException("Interner Fehler: Haltepunkt nicht erreicht");
        }
        int sp = bei.ende()[2];
        List<Entry> stack = erwartet(f, frame, sp0, s, prog);
        // self-check: simulator == expected layout of the stack frames, C interpreter == simulator
        if (sp != stack.get(stack.size() - 1).adresse()) {
            throw new IllegalStateException("Interner Fehler: sp passt nicht zum Rahmenmodell");
        }
        for (Entry e : stack) {
            Integer w = bei.geschrieben().get(e.adresse());
            if (w == null || w != e.wert()) {
                throw new IllegalStateException("Interner Fehler: Stackwort " + Tex.hex8(e.adresse()));
            }
        }
        String aufruf = ConventionCheck.aufruf(f.name, f.args(f.n));
        int ergebnis = ConventionCheck.cWert(f.cCode(), aufruf);
        if (ende.ende()[AsmText.reg("a0")] != ergebnis || f.value(f.n) != ergebnis || ende.ende()[2] != sp0) {
            throw new IllegalStateException("Interner Fehler: Ergebnis");
        }

        boolean zwei = f.saved().size() > 1;
        StringBuilder a = new StringBuilder();
        a.append("Das folgende Programm wird ab Adresse \\texttt{0x00400000} ausgeführt (links die Adresse jedes Befehls). "
                + "Zu Beginn gilt \\texttt{sp} = \\texttt{").append(Tex.hex8(sp0)).append("}").append(zwei ? ", " : " und ")
                .append("\\texttt{s0} = ").append(s[0]).append(zwei ? " und \\texttt{s1} = " + s[1] : "")
                .append(", alle anderen Register sind 0.\n");
        a.append(prog.listing(true, false));
        a.append("\\begin{enumerate}[label=\\alph*)]\n");
        a.append("\\item Welchen Wert hat \\texttt{sp}, wenn der mit (*) markierte Befehl zum ersten Mal ausgeführt wird?\n");
        a.append("\\item Geben Sie zu diesem Zeitpunkt den Inhalt des Stacks an: alle Speicherwörter von \\texttt{sp} bis "
                + "\\texttt{").append(Tex.hex8(sp0 - 4)).append("} mit Adresse und Wert.\n");
        a.append("\\item Welchen Wert hat \\texttt{a0} am Ende des Programms?\n");
        a.append("\\end{enumerate}\n");

        StringBuilder l = new StringBuilder();
        l.append("\\begin{enumerate}[label=\\alph*)]\n");
        List<Integer> aufrufe = f.arguments();
        l.append("\\item \\texttt{sp} = \\texttt{").append(Tex.hex8(sp)).append("}: ").append(aufrufe.size()).append(" Aufrufe von \\texttt{")
                .append(f.name).append("} (n = ").append(String.join(", ", aufrufe.stream().map(n -> Integer.toString(n)).toList()))
                .append(") mit je ").append(4 * frame.size()).append(" Byte Stackrahmen.\n");
        l.append("\\item \\begin{tabular}[t]{lrl}\n\\hline\n\\textbf{Adresse} & \\textbf{Wert} & \\textbf{Bedeutung} \\\\\n\\hline\n");
        for (int i = stack.size() - 1; i >= 0; i--) {
            Entry e = stack.get(i);
            l.append("\\texttt{").append(Tex.hex8(e.adresse())).append("} & ")
                    .append(e.bedeutung().startsWith("ra") ? "\\texttt{" + Tex.hex8(e.wert()) + "}" : Integer.toString(e.wert()))
                    .append(" & ").append(e.bedeutung()).append(" \\\\\n");
        }
        l.append("\\hline\n\\end{tabular}\\\\[2pt]\n(oben die kleinste Adresse = aktueller \\texttt{sp})\n");
        l.append("\\item \\texttt{a0} = ").append(ergebnis).append(", denn das Programm berechnet\\\\[2pt]\n");
        l.append("\\begin{lstlisting}[language=C]\n").append(AsmText.lst(f.cCode())).append("\\end{lstlisting}\n");
        l.append("mit ").append(f.term.usesX() ? "x = " + f.x + " und " : "").append("n = ").append(f.n).append(".\n");
        l.append("\\end{enumerate}\n");

        String frage = f.cCode().replace("\n", " ").replaceAll(" +", " ").trim() + " | " + aufruf + ", Rahmen "
                + String.join("/", frame) + ", sp=" + Tex.hex8(sp0) + ", s0=" + s[0] + (zwei ? ", s1=" + s[1] : "");
        String antwort = "sp=" + Tex.hex8(sp) + ", " + stack.size() + " Wörter, a0=" + ergebnis;
        return new Part("Stack nachvollziehen", a.toString(), l.toString(), frage, antwort);
    }

    /** Main program (arguments, call, end) and the function with a marked base case. */
    static AsmText program(ComposedRecursion f, List<String> frame) {
        return ConventionCheck.main(f.name, f.params(), f.args(f.n)).anhaengen(f.function(frame, true));
    }

    /** Expected stack: one frame per call, outermost call first, each from the highest address down. */
    static List<Entry> erwartet(ComposedRecursion f, List<String> frame, int sp0, int[] s, AsmText prog) {
        int raMain = returnAddress(prog, 1);
        int raRek = returnAddress(prog, 2);
        List<String> saved = f.saved();
        List<Integer> n = f.arguments();
        List<Entry> out = new ArrayList<>();
        int adr = sp0;
        for (int j = 0; j < n.size(); j++) {
            for (String reg : frame) {
                adr -= 4;
                if (reg.equals("ra")) {
                    out.add(new Entry(adr, j == 0 ? raMain : raRek, j == 0 ? "ra: zurück nach \\texttt{main}"
                            : "ra: zurück in \\texttt{" + f.name + "} (nach dem Aufruf)"));
                } else if (j == 0) {
                    out.add(new Entry(adr, s[reg.charAt(1) - '0'], reg + " von \\texttt{main} (Startwert)"));
                } else {
                    String item = saved.get(reg.charAt(1) - '0');
                    out.add(new Entry(adr, f.savedValue(item, n.get(j - 1)), reg + " des Aufrufers (dessen " + Tex.tt(item).replace("&", "\\&")
                            + (item.equals("n") || item.equals("x") ? "" : " mit n = " + n.get(j - 1)) + ")"));
                }
            }
        }
        return out;
    }

    /** Address after the nr-th "jal ra, f" (1 = in main, 2 = recursive call). */
    private static int returnAddress(AsmText prog, int nr) {
        int idx = 0;
        int treffer = 0;
        for (AsmText.Line z : prog.zeilen()) {
            if (z.befehl() == null) {
                continue;
            }
            idx++;
            if (z.befehl().startsWith("jal  ra,") && ++treffer == nr) {
                return RiscvParser.TEXT_BASE + 4 * idx;
            }
        }
        throw new IllegalStateException("kein rekursiver Aufruf");
    }
}
