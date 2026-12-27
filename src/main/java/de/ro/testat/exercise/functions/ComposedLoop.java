package de.ro.testat.exercise.functions;

import java.util.Arrays;
import java.util.Random;

/**
 * Random loop over the arrays a and b for {@link ArrayToAssembler}, put together from building blocks: index
 * range, value, optional condition and what happens with the value (add up, count or store).
 *
 * <p>Sources: related to [YCER11]. See SOURCES.md.
 */
final class ComposedLoop {

    enum Range { ALL, FROM_1, EVERY_SECOND, BACKWARDS }

    /** Value per iteration. */
    enum Value {
        A, A_PLUS_B, A_MINUS_B, A_TIMES_B, SCALED, A_PREVIOUS, A_TIMES_I;

        boolean usesB() {
            return this == A_PLUS_B || this == A_MINUS_B || this == A_TIMES_B;
        }
    }

    enum Condition {
        NONE, A_LESS, A_GREATER, A_LESS_B, A_EVEN;

        boolean usesB() {
            return this == A_LESS_B;
        }
    }

    enum Action {
        SUM, DIFFERENCE, COUNT, STORE_A, STORE_B;

        boolean inMemory() {
            return this == STORE_A || this == STORE_B;
        }
    }

    final Range range;
    final Value value;
    final Condition condition;
    final Action action;
    final int factor;

    private ComposedLoop(Random rng) {
        range = Range.values()[rng.nextInt(Range.values().length)];
        value = Value.values()[rng.nextInt(Value.values().length)];
        condition = Condition.values()[rng.nextInt(Condition.values().length)];
        action = Action.values()[rng.nextInt(Action.values().length)];
        factor = 2 + rng.nextInt(4);
    }

    static ComposedLoop draw(Random rng) {
        for (int attempt = 0; attempt < 1000; attempt++) {
            ComposedLoop l = new ComposedLoop(rng);
            if (l.suitable()) {
                return l;
            }
        }
        throw new IllegalStateException("Keine passende Schleife gefunden");
    }

    /** Visible effect: the condition is true and false at least once, and the result is not 0 or the array changes. */
    boolean hasEffect(int[] a, int[] b, int limit) {
        int n = a.length;
        int[] x = a.clone();
        int[] y = b.clone();
        int hits = 0;
        int misses = 0;
        int result = 0;
        int step = range == Range.BACKWARDS ? -1 : range == Range.EVERY_SECOND ? 2 : 1;
        for (int i = range == Range.BACKWARDS ? n - 1 : range == Range.FROM_1 ? 1 : 0; i >= 0 && i < n; i += step) {
            boolean hit = switch (condition) {
                case NONE -> true;
                case A_LESS -> x[i] < limit;
                case A_GREATER -> x[i] > limit;
                case A_LESS_B -> x[i] < y[i];
                case A_EVEN -> x[i] % 2 == 0;
            };
            if (!hit) {
                misses++;
                continue;
            }
            hits++;
            int v = switch (value) {
                case A -> x[i];
                case A_PLUS_B -> x[i] + y[i];
                case A_MINUS_B -> x[i] - y[i];
                case A_TIMES_B -> x[i] * y[i];
                case SCALED -> x[i] * factor;
                case A_PREVIOUS -> x[i] + x[i - 1];
                case A_TIMES_I -> x[i] * i;
            };
            switch (action) {
                case SUM -> result += v;
                case DIFFERENCE -> result -= v;
                case COUNT -> result++;
                case STORE_A -> x[i] = v;
                case STORE_B -> y[i] = v;
            }
        }
        boolean changed = !Arrays.equals(a, x) || !Arrays.equals(b, y);
        return hits > 0 && (condition == Condition.NONE || misses > 0) && (action.inMemory() ? changed : result != 0);
    }

    private boolean suitable() {
        if (value == Value.A_PREVIOUS && range != Range.FROM_1) {
            return false; // a[i - 1] needs i >= 1
        }
        if (action == Action.COUNT) {
            return condition != Condition.NONE && value == Value.A; // the value is not used
        }
        if (action == Action.STORE_A && value == Value.A) {
            return false; // a[i] = a[i]
        }
        // b is only an input or only the result
        return action != Action.STORE_B || !usesInputB();
    }

    boolean usesInputB() {
        return value.usesB() || condition.usesB();
    }

    /** Is there an array b in the data segment? */
    boolean twoArrays() {
        return usesInputB() || action == Action.STORE_B;
    }

    // --- C

    private String valueText() {
        return switch (value) {
            case A -> "a[i]";
            case A_PLUS_B -> "a[i] + b[i]";
            case A_MINUS_B -> "a[i] - b[i]";
            case A_TIMES_B -> "a[i] * b[i]";
            case SCALED -> "a[i] * " + factor;
            case A_PREVIOUS -> "a[i] + a[i - 1]";
            case A_TIMES_I -> "a[i] * i";
        };
    }

    private String conditionText(int limit) {
        return switch (condition) {
            case NONE -> "";
            case A_LESS -> "a[i] < " + limit;
            case A_GREATER -> "a[i] > " + limit;
            case A_LESS_B -> "a[i] < b[i]";
            case A_EVEN -> "a[i] % 2 == 0";
        };
    }

    String cCode(int n, int limit) {
        String head = switch (range) {
            case ALL -> "for (int i = 0; i < " + n + "; i++) {\n";
            case FROM_1 -> "for (int i = 1; i < " + n + "; i++) {\n";
            case EVERY_SECOND -> "for (int i = 0; i < " + n + "; i = i + 2) {\n";
            case BACKWARDS -> "for (int i = " + (n - 1) + "; i >= 0; i--) {\n";
        };
        String v = valueText();
        String body = switch (action) {
            case SUM -> "result = result + " + v + ";\n";
            case DIFFERENCE -> "result = result - " + (value == Value.A_PLUS_B || value == Value.A_MINUS_B || value == Value.A_PREVIOUS
                    ? "(" + v + ")" : v) + ";\n";
            case COUNT -> "result = result + 1;\n";
            case STORE_A -> "a[i] = " + v + ";\n";
            case STORE_B -> "b[i] = " + v + ";\n";
        };
        return (action.inMemory() ? "" : "int result = 0;\n") + head
                + (condition == Condition.NONE ? "    " + body
                : "    if (" + conditionText(limit) + ") {\n        " + body + "    }\n")
                + "}\n";
    }

    // --- RISC-V: t0 = a, t1 = b, t2 = i, t3 = end, t4 = address of a[i], t5 = a[i], t6 = b[i], a0 = result

    AsmText asm(int[] a, int[] b, int limit) {
        int n = a.length;
        boolean storeB = action == Action.STORE_B;
        boolean skip = condition != Condition.NONE;
        AsmText t = new AsmText();
        ArrayToAssembler.data(t, a, twoArrays() ? b : null);
        if (!action.inMemory()) {
            t.b("li   a0, 0", "result = 0");
        }
        t.b("li   t2, " + (range == Range.BACKWARDS ? n - 1 : range == Range.FROM_1 ? 1 : 0), "i");
        if (range != Range.BACKWARDS) {
            t.b("li   t3, " + n, "Grenze");
        }
        t.marke("L1");
        String end = skip ? "L3" : "L2";
        if (range == Range.BACKWARDS) {
            t.b("blt  t2, zero, " + end, "Schleife beenden, wenn i < 0");
        } else {
            t.b("bge  t2, t3, " + end, "Schleife beenden, wenn i >= " + n);
        }
        t.b("slli a2, t2, 2", "Offset i * 4");
        t.b("add  t4, t0, a2", "Adresse von a[i]");
        t.b("lw   t5, 0(t4)", "a[i]");
        if (twoArrays()) {
            t.b("add  a3, t1, a2", "Adresse von b[i]");
        }
        if (usesInputB()) {
            t.b("lw   t6, 0(a3)", "b[i]");
        }
        switch (condition) {
            case NONE -> {
            }
            case A_LESS -> {
                t.b("li   a4, " + limit);
                t.b("bge  t5, a4, L2", "a[i] >= " + limit + ": überspringen");
            }
            case A_GREATER -> {
                t.b("li   a4, " + limit);
                t.b("ble  t5, a4, L2", "a[i] <= " + limit + ": überspringen");
            }
            case A_LESS_B -> t.b("bge  t5, t6, L2", "a[i] >= b[i]: überspringen");
            case A_EVEN -> {
                t.b("andi a4, t5, 1", "unterstes Bit: 1 = ungerade");
                t.b("bne  a4, zero, L2", "ungerade: überspringen");
            }
        }
        if (action == Action.COUNT) {
            t.b("addi a0, a0, 1", "result = result + 1");
        } else {
            switch (value) {
                case A -> {
                }
                case A_PLUS_B -> t.b("add  t5, t5, t6");
                case A_MINUS_B -> t.b("sub  t5, t5, t6");
                case A_TIMES_B -> t.b("mul  t5, t5, t6");
                case SCALED -> {
                    t.b("li   a5, " + factor);
                    t.b("mul  t5, t5, a5");
                }
                case A_PREVIOUS -> {
                    t.b("lw   a5, -4(t4)", "a[i - 1]");
                    t.b("add  t5, t5, a5");
                }
                case A_TIMES_I -> t.b("mul  t5, t5, t2");
            }
            switch (action) {
                case SUM -> t.b("add  a0, a0, t5");
                case DIFFERENCE -> t.b("sub  a0, a0, t5");
                default -> t.b("sw   t5, 0(" + (storeB ? "a3" : "t4") + ")", (storeB ? "b[i]" : "a[i]") + " schreiben");
            }
        }
        if (skip) {
            t.marke("L2");
        }
        t.b("addi t2, t2, " + switch (range) {
            case ALL, FROM_1 -> "1";
            case EVERY_SECOND -> "2";
            case BACKWARDS -> "-1";
        }, "nächstes i");
        t.b("j    L1");
        t.marke(end);
        t.b("li   a7, 10");
        t.b("ecall");
        return t;
    }
}
