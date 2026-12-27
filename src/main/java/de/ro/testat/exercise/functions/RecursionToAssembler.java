package de.ro.testat.exercise.functions;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Selection;

import java.util.List;
import java.util.Random;

/**
 * "Rekursive Funktion in RISC-V": translate a random recursive C function ({@link RecursionForms})
 * following the calling convention, plus a main program. Checked against the C interpreter, also in
 * strict mode.
 *
 * <p>Sources: [HH21, ch. 6], [RV-psABI]. See SOURCES.md.
 */
public final class RecursionToAssembler implements Exercise {

    private final String auswahl;
    private final List<RecursionForms.Form> pool;

    public RecursionToAssembler() {
        this("zufall");
    }

    /** @param auswahl "zufall" or shapes, e.g. "potenz,binom" */
    public RecursionToAssembler(String auswahl) {
        this.auswahl = Selection.normal(auswahl);
        this.pool = Selection.formen(auswahl, RecursionForms.Form.class, false, "rekursion");
    }

    @Override
    public String id() {
        return "rekursion";
    }

    @Override
    public String describe() {
        return id() + "(" + auswahl + ")";
    }

    @Override
    public List<String> preamble() {
        return List.of("\\usepackage{amsmath}");
    }

    /** Without a parameter two of three functions are composed, the others are known shapes (fib, gcd, ...). */
    private RecursionForms.Form form(Random rng) {
        if (auswahl.equalsIgnoreCase("zufall")) {
            return rng.nextInt(3) > 0 ? RecursionForms.Form.BAUKASTEN
                    : RecursionForms.CLASSIC.get(rng.nextInt(RecursionForms.CLASSIC.size()));
        }
        return pool.get(rng.nextInt(pool.size()));
    }

    @Override
    public Part generate(Random rng) {
        RecursionForms.Form form = form(rng);
        RecursionForms.Instance f = RecursionForms.erzeuge(form, rng);

        // values from the C interpreter, check the model solution against them
        List<String> kontrolle = ConventionCheck.kontrollwerte(f.cCode(), f.funktion(), f.name(), f.params(), f.kontrolle());
        String aufruf = ConventionCheck.aufruf(f.name(), f.aufgabe());
        int ergebnis = ConventionCheck.geprueft(f.cCode(), f.funktion(), f.name(), f.params(), f.aufgabe());

        StringBuilder a = new StringBuilder();
        a.append("Gegeben ist folgende rekursive C-Funktion:\n");
        a.append("\\begin{lstlisting}[language=C]\n").append(AsmText.lst(f.cCode())).append("\\end{lstlisting}\n");
        a.append("\\begin{enumerate}[label=\\alph*)]\n");
        a.append("\\item Implementieren Sie \\texttt{").append(f.name()).append("} in RISC-V-Assembler. Halten Sie sich an die "
                + "Aufrufkonventionen: ").append(argumentText(f.params())).append(" und das Ergebnis in \\texttt{a0}; "
                + "\\texttt{ra} und alle Werte, die über einen Aufruf hinweg benötigt werden, sichern Sie auf dem Stack. "
                + "Für Multiplikation, Division und Rest dürfen Sie die M-Erweiterung verwenden.\n");
        a.append(ConventionCheck.hauptprogrammItem(aufruf));
        a.append("\\end{enumerate}\n");

        AsmText loesung = ConventionCheck.main(f.name(), f.params(), f.aufgabe()).anhaengen(f.funktion());
        StringBuilder l = new StringBuilder();
        l.append(ConventionCheck.LOESUNG_EINLEITUNG).append("):\n");
        l.append(loesung.listing(false, true));
        l.append("{\\sloppy Kontrollwerte (Ergebnis in \\texttt{a0}): ").append(String.join(", ", kontrolle))
                .append(". Mit \\texttt{").append(aufruf).append("} muss am Ende \\texttt{a0} = ").append(ergebnis)
                .append(" sein.\\par}\n");
        l.append("\\textbf{Worauf achten:}\n\\begin{itemize}\n"
                + "\\item Stackrahmen am Anfang anlegen und vor \\texttt{ret} wieder freigeben (\\texttt{sp} am Ende wie am Anfang).\n"
                + "\\item \\texttt{ra} vor dem rekursiven Aufruf sichern und danach wiederherstellen.\n"
                + "\\item Nach einem Aufruf sind alle \\texttt{t}- und \\texttt{a}-Register (außer dem Ergebnis in \\texttt{a0}) "
                + "unbrauchbar; benutzte \\texttt{s}-Register selbst sichern.\n");
        for (String h : f.hinweise()) {
            l.append("\\item ").append(h).append('\n');
        }
        l.append("\\end{itemize}\n");

        String frage = f.cCode().replace("\n", " ").replaceAll(" +", " ").trim() + " | main: " + aufruf;
        String antwort = aufruf + " = " + ergebnis;
        return new Part("Rekursive Funktion in RISC-V", a.toString(), l.toString(), frage, antwort);
    }

    /** "Das Argument n steht in a0" or "Die Argumente x, n stehen in a0, a1". */
    static String argumentText(List<String> params) {
        if (params.size() == 1) {
            return "Das Argument \\texttt{" + params.get(0) + "} steht in \\texttt{a0}";
        }
        StringBuilder p = new StringBuilder();
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < params.size(); i++) {
            p.append(i == 0 ? "" : i == params.size() - 1 ? " und " : ", ").append("\\texttt{").append(params.get(i)).append("}");
            r.append(i == 0 ? "" : i == params.size() - 1 ? " und " : ", ").append("\\texttt{a").append(i).append("}");
        }
        return "Die Argumente " + p + " stehen in " + r;
    }
}
