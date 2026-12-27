package de.ro.testat.exercise.functions;

import static de.ro.testat.latex.Tex.tt;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Random recursive function f(n) or f(x, n) put together from building blocks: base case, step, term,
 * combination and an optional branch for even n. At least one value always has to survive the call. Used by
 * {@link RecursionForms} (translate it) and {@link StackTrace} (follow it). Drawn again until recursion depth,
 * length and values fit (generate-and-test).
 *
 * <p>Sources: related to [YCER11]. See SOURCES.md.
 */
final class ComposedRecursion {

    /** Next argument; all are 0 or more for n &gt;= 0 as long as the base case does not apply. */
    enum Step {
        MINUS_1, MINUS_2, HALF, THIRD;

        int apply(int n) {
            return switch (this) {
                case MINUS_1 -> n - 1;
                case MINUS_2 -> n - 2;
                case HALF -> n / 2;
                case THIRD -> n / 3;
            };
        }

        String text() {
            return switch (this) {
                case MINUS_1 -> "n - 1";
                case MINUS_2 -> "n - 2";
                case HALF -> "n / 2";
                case THIRD -> "n / 3";
            };
        }
    }

    enum Condition { LESS, LESS_EQUAL, ZERO }

    /** Term that is combined with the result of the call; the last three need x. */
    enum Term {
        N, K_TIMES_N, SQUARE, REMAINDER, N_PLUS_K, MASK, X, X_PLUS_N, X_TIMES_N;

        boolean usesX() {
            return this == X || this == X_PLUS_N || this == X_TIMES_N;
        }

        boolean usesN() {
            return this != X;
        }
    }

    enum Combination { TERM_PLUS_F, F_MINUS_TERM, TERM_MINUS_F, SCALED_F_PLUS_TERM, TERM_TIMES_F }

    private static final int MAX_VALUE = 100_000;
    /** Smaller, because it is calculated by hand. */
    private static final int MAX_VALUE_STACK = 999;

    final String name;
    final Step step;
    final Condition condition;
    final int limit;
    /** Base case returns n instead of the constant base. */
    final boolean baseIsN;
    final int base;
    final Term term;
    final int k;
    final Combination combination;
    final int factor;
    /** 0 = no branch, otherwise f(..) + evenBonus for even n. */
    final int evenBonus;
    /** The term is computed before the call and saved instead of its operands (stack exercise). */
    final boolean termFirst;
    /** Arguments of the main program. */
    final int x;
    final int n;

    private ComposedRecursion(Random rng, boolean forStack) {
        name = RecursiveFunction.NAMEN.get(rng.nextInt(RecursiveFunction.NAMEN.size()));
        step = Step.values()[rng.nextInt(4)];
        condition = Condition.values()[rng.nextInt(3)];
        limit = condition == Condition.ZERO ? 0 : 1 + rng.nextInt(3);
        baseIsN = !forStack && condition != Condition.ZERO && rng.nextInt(3) == 0;
        base = rng.nextInt(4);
        boolean second = rng.nextInt(3) == 0;
        term = second ? Term.values()[6 + rng.nextInt(3)] : Term.values()[rng.nextInt(6)];
        k = term == Term.MASK ? (rng.nextBoolean() ? 3 : 7) : 2 + rng.nextInt(4);
        combination = Combination.values()[rng.nextInt(5)];
        factor = 2 + rng.nextInt(2);
        evenBonus = !forStack && rng.nextInt(3) == 0 ? 1 + rng.nextInt(5) : 0;
        termFirst = forStack && rng.nextBoolean();
        x = 2 + rng.nextInt(4);
        n = switch (step) {
            case MINUS_1 -> 3 + rng.nextInt(4);
            case MINUS_2 -> 5 + rng.nextInt(6);
            case HALF -> 8 + rng.nextInt(50);
            case THIRD -> 20 + rng.nextInt(120);
        };
    }

    /** For translating: 4 to 8 calls, function with 14 to 20 instructions. */
    static ComposedRecursion forTranslation(Random rng) {
        return draw(rng, false);
    }

    /** For the stack exercise: 3 or 4 calls, constant base case, no additional branch. */
    static ComposedRecursion forStack(Random rng) {
        return draw(rng, true);
    }

    private static ComposedRecursion draw(Random rng, boolean forStack) {
        for (int attempt = 0; attempt < 5000; attempt++) {
            ComposedRecursion r = new ComposedRecursion(rng, forStack);
            if (r.suitable(forStack)) {
                return r;
            }
        }
        throw new IllegalStateException("Keine passende Rekursion gefunden");
    }

    private boolean suitable(boolean forStack) {
        if (step == Step.MINUS_2 && condition != Condition.LESS_EQUAL && limit < 2) {
            return false; // n - 2 could jump over the base case
        }
        if (combination == Combination.TERM_TIMES_F && (term == Term.REMAINDER || term == Term.MASK || base == 0 && !baseIsN)) {
            return false; // often 0
        }
        if (evenBonus > 0 && !term.usesN()) {
            return false;
        }
        // n - 2 keeps n even or odd, and after the branch for even n the rest is odd: n % 2 would be constant
        if ((step == Step.MINUS_2 || evenBonus > 0) && term == Term.REMAINDER && k == 2) {
            return false;
        }
        List<Integer> recursive = arguments().subList(0, arguments().size() - 1); // without the base case
        if (evenBonus > 0 && (recursive.stream().allMatch(m -> m % 2 == 0) || recursive.stream().allMatch(m -> m % 2 != 0))) {
            return false; // the main program would only use one of the branches
        }
        // stack exercise: different values in the frames, otherwise it does not matter which one is saved
        if (forStack && saved().stream().allMatch(s -> recursive.stream().allMatch(m -> savedValue(s, m) == savedValue(s, n)))) {
            return false;
        }
        int depth = arguments().size();
        if (forStack ? depth < 3 || depth > 4 : depth < 4 || depth > 8) {
            return false;
        }
        if (!forStack) {
            long size = function(frame(), false).zeilen().stream().filter(z -> z.befehl() != null).count();
            if (size < 14 || size > 20) {
                return false;
            }
        }
        boolean constant = true;
        for (int i = 0; i <= n; i++) {
            constant &= value(i) == value(n);
            if (Math.abs(value(i)) > (forStack ? MAX_VALUE_STACK : MAX_VALUE)) {
                return false;
            }
        }
        return !constant && Math.abs(value(n)) >= 2;
    }

    // --- meaning

    boolean isBase(int m) {
        return switch (condition) {
            case LESS -> m < limit;
            case LESS_EQUAL -> m <= limit;
            case ZERO -> m == 0;
        };
    }

    int term(int m) {
        return switch (term) {
            case N -> m;
            case K_TIMES_N -> k * m;
            case SQUARE -> m * m;
            case REMAINDER -> m % k;
            case N_PLUS_K -> m + k;
            case MASK -> m & k;
            case X -> x;
            case X_PLUS_N -> x + m;
            case X_TIMES_N -> x * m;
        };
    }

    /** f(x, m) for the x of the main program. */
    int value(int m) {
        if (isBase(m)) {
            return baseIsN ? m : base;
        }
        int f = value(step.apply(m));
        if (evenBonus > 0 && m % 2 == 0) {
            return f + evenBonus;
        }
        return switch (combination) {
            case TERM_PLUS_F -> term(m) + f;
            case F_MINUS_TERM -> f - term(m);
            case TERM_MINUS_F -> term(m) - f;
            case SCALED_F_PLUS_TERM -> factor * f + term(m);
            case TERM_TIMES_F -> term(m) * f;
        };
    }

    /** n of every call, outermost first, including the base case. */
    List<Integer> arguments() {
        List<Integer> out = new ArrayList<>(List.of(n));
        while (!isBase(out.get(out.size() - 1))) {
            out.add(step.apply(out.get(out.size() - 1)));
        }
        return out;
    }

    // --- C

    List<String> params() {
        return term.usesX() ? List.of("x", "n") : List.of("n");
    }

    int[] args(int m) {
        return term.usesX() ? new int[]{x, m} : new int[]{m};
    }

    String conditionText() {
        return switch (condition) {
            case LESS -> "n < " + limit;
            case LESS_EQUAL -> "n <= " + limit;
            case ZERO -> "n == 0";
        };
    }

    String termText() {
        return switch (term) {
            case N -> "n";
            case K_TIMES_N -> k + " * n";
            case SQUARE -> "n * n";
            case REMAINDER -> "n % " + k;
            case N_PLUS_K -> "(n + " + k + ")";
            case MASK -> "(n & " + k + ")";
            case X -> "x";
            case X_PLUS_N -> "(x + n)";
            case X_TIMES_N -> "x * n";
        };
    }

    String callText() {
        return name + "(" + (term.usesX() ? "x, " : "") + step.text() + ")";
    }

    String cCode() {
        String t = termText();
        String f = callText();
        String rek = switch (combination) {
            case TERM_PLUS_F -> t + " + " + f;
            case F_MINUS_TERM -> f + " - " + t;
            case TERM_MINUS_F -> t + " - " + f;
            case SCALED_F_PLUS_TERM -> factor + " * " + f + " + " + t;
            case TERM_TIMES_F -> t + " * " + f;
        };
        return "int " + name + "(" + (term.usesX() ? "int x, " : "") + "int n) {\n"
                + "    if (" + conditionText() + ")\n"
                + "        return " + (baseIsN ? "n" : Integer.toString(base)) + ";\n"
                + (evenBonus > 0 ? "    if (n % 2 == 0)\n        return " + f + " + " + evenBonus + ";\n" : "")
                + "    return " + rek + ";\n"
                + "}\n";
    }

    // --- RISC-V

    /** What is kept in s0, s1, ... across the call: "n", "x" or the term itself. */
    List<String> saved() {
        List<String> out = new ArrayList<>();
        if (termFirst) {
            out.add(termText());
            return out;
        }
        if (term.usesN()) {
            out.add("n");
        }
        if (term.usesX()) {
            out.add("x");
        }
        return out;
    }

    /** Value of a saved item (see {@link #saved}) in the call with argument m. */
    int savedValue(String item, int m) {
        return termFirst ? term(m) : item.equals("n") ? m : x;
    }

    /** Usual frame from the highest address: ra, s0, s1. */
    List<String> frame() {
        List<String> out = new ArrayList<>(List.of("ra"));
        for (int i = 0; i < saved().size(); i++) {
            out.add("s" + i);
        }
        return out;
    }

    /**
     * Function in assembly.
     *
     * @param frame    saved registers from the highest address down
     * @param markBase mark the first instruction of the base case with (*)
     */
    AsmText function(List<String> frame, boolean markBase) {
        List<String> saved = saved();
        int bytes = 4 * frame.size();
        String regN = term.usesX() ? "a1" : "a0";
        AsmText t = new AsmText();
        t.marke(name);
        t.b("addi sp, sp, -" + bytes, "Platz für " + String.join(", ", frame));
        for (int i = 0; i < frame.size(); i++) {
            t.b("sw   " + frame.get(i) + ", " + (bytes - 4 - 4 * i) + "(sp)",
                    frame.get(i).equals("ra") ? "Rücksprungadresse sichern" : frame.get(i) + " des Aufrufers sichern");
        }
        if (condition == Condition.ZERO) {
            t.b("bne  " + regN + ", zero, L1", "n != 0: Rekursion");
        } else {
            t.b("addi t0, zero, " + limit);
            t.b(condition == Condition.LESS ? "bge  " + regN + ", t0, L1" : "blt  t0, " + regN + ", L1",
                    "n " + (condition == Condition.LESS ? ">= " : "> ") + limit + ": Rekursion");
        }
        if (!baseIsN) {
            if (markBase) {
                t.markiert("addi a0, zero, " + base, "Basisfall");
            } else {
                t.b("addi a0, zero, " + base, "Basisfall");
            }
            t.b("jal  zero, L2");
        } else if (term.usesX()) {
            t.b("addi a0, a1, 0", "Basisfall: Ergebnis n");
            t.b("jal  zero, L2");
        } else {
            t.b("jal  zero, L2", "Basisfall: Ergebnis n steht schon in a0");
        }
        t.marke("L1");
        if (termFirst) {
            term(t, "s0", regN, "a0", termText() + " (muss den Aufruf überleben)");
        } else {
            for (int i = 0; i < saved.size(); i++) {
                t.b("addi s" + i + ", " + (saved.get(i).equals("n") ? regN : "a0") + ", 0", saved.get(i) + " sichern");
            }
        }
        switch (step) {
            case MINUS_1 -> t.b("addi " + regN + ", " + regN + ", -1", "n - 1");
            case MINUS_2 -> t.b("addi " + regN + ", " + regN + ", -2", "n - 2");
            case HALF -> t.b("srai " + regN + ", " + regN + ", 1", "n / 2 (n >= 0)");
            case THIRD -> {
                t.b("addi t0, zero, 3");
                t.b("div  " + regN + ", " + regN + ", t0", "n / 3");
            }
        }
        t.b("jal  ra, " + name, term.usesX() ? "x steht noch in a0" : null);
        if (evenBonus > 0) {
            t.b("andi t0, s0, 1", "n % 2");
            t.b("bne  t0, zero, L3", "n ungerade");
            t.b("addi a0, a0, " + evenBonus);
            t.b("jal  zero, L2");
            t.marke("L3");
        }
        String reg = "t1";
        if (termFirst || term == Term.N || term == Term.X) {
            reg = "s0";
        } else {
            term(t, "t1", "s0", "s1", termText());
        }
        switch (combination) {
            case TERM_PLUS_F -> t.b("add  a0, " + reg + ", a0");
            case F_MINUS_TERM -> t.b("sub  a0, a0, " + reg);
            case TERM_MINUS_F -> t.b("sub  a0, " + reg + ", a0");
            case SCALED_F_PLUS_TERM -> {
                t.b("addi t2, zero, " + factor);
                t.b("mul  a0, a0, t2", factor + " * " + callText());
                t.b("add  a0, a0, " + reg);
            }
            case TERM_TIMES_F -> t.b("mul  a0, " + reg + ", a0");
        }
        t.marke("L2");
        for (int i = frame.size() - 1; i >= 0; i--) {
            t.b("lw   " + frame.get(i) + ", " + (bytes - 4 - 4 * i) + "(sp)", i == frame.size() - 1 ? "gesicherte Register zurück" : null);
        }
        t.b("addi sp, sp, " + bytes, "Stack freigeben");
        t.b("jalr zero, 0(ra)", "ret");
        return t;
    }

    /** ziel = term, computed from n and x in the given registers. */
    private void term(AsmText t, String ziel, String regN, String regX, String comment) {
        switch (term) {
            case N -> t.b("addi " + ziel + ", " + regN + ", 0", comment);
            case K_TIMES_N -> {
                t.b("addi t0, zero, " + k);
                t.b("mul  " + ziel + ", t0, " + regN, comment);
            }
            case SQUARE -> t.b("mul  " + ziel + ", " + regN + ", " + regN, comment);
            case REMAINDER -> {
                t.b("addi t0, zero, " + k);
                t.b("rem  " + ziel + ", " + regN + ", t0", comment);
            }
            case N_PLUS_K -> t.b("addi " + ziel + ", " + regN + ", " + k, comment);
            case MASK -> t.b("andi " + ziel + ", " + regN + ", " + k, comment);
            case X -> t.b("addi " + ziel + ", " + regX + ", 0", comment);
            case X_PLUS_N -> t.b("add  " + ziel + ", " + regX + ", " + regN, comment);
            case X_TIMES_N -> t.b("mul  " + ziel + ", " + regX + ", " + regN, comment);
        }
    }

    /** As a task for {@link RecursionToAssembler}. */
    RecursionForms.Instance instance() {
        List<int[]> check = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            check.add(args(i));
        }
        if (n > 5) {
            check.add(args((n + 4) / 2));
        }
        List<String> hints = new ArrayList<>();
        List<String> saved = saved();
        hints.add("Nach dem Aufruf " + (saved.size() > 1 ? "werden " + tt("n") + " und " + tt("x") + " noch gebraucht: in "
                + tt("s0") + " und " + tt("s1") : "wird " + tt(saved.get(0)) + " noch gebraucht: in " + tt("s0"))
                + " (selbst gesichert) oder auf dem Stack aufbewahren.");
        if (term.usesX()) {
            hints.add("Zwei Argumente: " + tt("x") + " in " + tt("a0") + ", " + tt("n") + " in " + tt("a1") + ".");
        }
        if (step == Step.HALF) {
            hints.add(tt("n / 2") + " als " + tt("srai") + " oder " + tt("div") + " -- für " + tt("n") + " $\\geq 0$ gleichwertig.");
        }
        if (evenBonus > 0) {
            hints.add("Beide Zweige enthalten denselben Aufruf. Er darf einmal vor oder je einmal in den Zweigen stehen.");
        }
        if (combination == Combination.F_MINUS_TERM || combination == Combination.TERM_MINUS_F) {
            hints.add("Bei " + tt("sub") + " auf die Reihenfolge der Operanden achten.");
        }
        return new RecursionForms.Instance(RecursionForms.Form.BAUKASTEN, name, params(), cCode(), function(frame(), false),
                check, args(n), hints);
    }
}
