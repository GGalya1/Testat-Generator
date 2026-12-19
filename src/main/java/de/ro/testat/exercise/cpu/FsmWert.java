package de.ro.testat.exercise.cpu;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Symbolic value in the multicycle datapath ({@link FsmTrainer}). Atoms: pc (OldPC), rs1, rs2, imm, 4;
 * sums, memory contents, ALU operations and the conditional PC of a branch. {@link #key} is the
 * canonical form for comparing, {@link #text} the display for students.
 */
public final class FsmWert {

    /** Order of atoms in sums (as in the lecture: PC + imm, rs1 + imm). */
    static final List<String> ATOME = List.of("pc", "rs1", "rs2", "imm", "4");

    /** Undefined value (missing signal, field not in the format, ...). */
    static final FsmWert UNBEKANNT = new FsmWert("?", "?", null, List.of(), List.of());

    final String key;
    final String text;
    /** null = atom or sum of atoms; otherwise "M", "add", "sub", "and", "or", "slt", "mul", "wenn". */
    final String op;
    final List<FsmWert> args;
    /** Atoms of a sum (an atom = sum with one term), otherwise empty. */
    final List<String> summanden;

    private FsmWert(String key, String text, String op, List<FsmWert> args, List<String> summanden) {
        this.key = key;
        this.text = text;
        this.op = op;
        this.args = args;
        this.summanden = summanden;
    }

    static FsmWert atom(String a) {
        if (!ATOME.contains(a)) {
            throw new IllegalArgumentException("Unbekanntes Atom: " + a);
        }
        return summe(List.of(a));
    }

    private static FsmWert summe(List<String> atome) {
        List<String> s = new ArrayList<>(atome);
        s.sort((x, y) -> Integer.compare(ATOME.indexOf(x), ATOME.indexOf(y)));
        StringBuilder k = new StringBuilder();
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < s.size(); i++) {
            k.append(i > 0 ? "+" : "").append(s.get(i));
            t.append(i > 0 ? " + " : "").append(s.get(i).equals("pc") ? "PC" : s.get(i));
        }
        return new FsmWert(k.toString(), t.toString(), null, List.of(), List.copyOf(s));
    }

    boolean bekannt() {
        return this != UNBEKANNT;
    }

    boolean gleich(FsmWert o) {
        return o != null && key.equals(o.key);
    }

    private boolean istSumme() {
        return bekannt() && op == null;
    }

    /** Needs parentheses as operand of another operation. */
    private boolean zusammengesetzt() {
        return (istSumme() && summanden.size() > 1) || "add".equals(op) || "sub".equals(op) || "and".equals(op)
                || "or".equals(op) || "mul".equals(op);
    }

    private String geklammert() {
        return zusammengesetzt() ? "(" + text + ")" : text;
    }

    /** ALU result for an operation (add, sub, and, or, slt, mul); null operation = undefined. */
    static FsmWert alu(String operation, FsmWert x, FsmWert y) {
        if (operation == null || !x.bekannt() || !y.bekannt()) {
            return UNBEKANNT;
        }
        if (operation.equals("add") && x.istSumme() && y.istSumme()) {
            List<String> s = new ArrayList<>(x.summanden);
            s.addAll(y.summanden);
            return summe(s);
        }
        boolean kommutativ = !operation.equals("sub") && !operation.equals("slt");
        if (kommutativ && vergleich(x, y) > 0) {
            FsmWert z = x;
            x = y;
            y = z;
        }
        String text = switch (operation) {
            case "add" -> x.geklammert() + " + " + y.geklammert();
            case "sub" -> x.geklammert() + " - " + y.geklammert();
            case "and" -> x.geklammert() + " AND " + y.geklammert();
            case "or" -> x.geklammert() + " OR " + y.geklammert();
            case "mul" -> x.geklammert() + " * " + y.geklammert();
            case "slt" -> "(" + x.text + " < " + y.text + " ? 1 : 0)";
            default -> throw new IllegalArgumentException("Unbekannte ALU-Operation: " + operation);
        };
        return new FsmWert(operation + "(" + x.key + "," + y.key + ")", text, operation, List.of(x, y), List.of());
    }

    /** Operand order for commutative operations as in the lecture (rs1 before imm). */
    private static int vergleich(FsmWert x, FsmWert y) {
        int rx = x.istSumme() ? ATOME.indexOf(x.summanden.get(0)) : ATOME.size();
        int ry = y.istSumme() ? ATOME.indexOf(y.summanden.get(0)) : ATOME.size();
        return rx != ry ? Integer.compare(rx, ry) : x.key.compareTo(y.key);
    }

    static FsmWert mem(FsmWert adresse) {
        if (!adresse.bekannt()) {
            return UNBEKANNT;
        }
        return new FsmWert("M[" + adresse.key + "]", "Mem[" + adresse.text + "]", "M", List.of(adresse), List.of());
    }

    /** PC after a branch: dann if null0 = 0 (ALU zero flag), otherwise sonst. */
    static FsmWert wenn(FsmWert null0, FsmWert dann, FsmWert sonst) {
        if (!null0.bekannt() || !dann.bekannt() || !sonst.bekannt()) {
            return UNBEKANNT;
        }
        return new FsmWert("wenn(" + null0.key + "," + dann.key + "," + sonst.key + ")",
                "falls " + bedingung(null0) + ": " + dann.text + ", sonst " + sonst.text, "wenn",
                List.of(null0, dann, sonst), List.of());
    }

    /** Zero = 1 as condition: "rs1 = rs2" for rs1 - rs2, otherwise "x = 0". */
    static String bedingung(FsmWert null0) {
        if ("sub".equals(null0.op)) {
            return null0.args.get(0).text + " = " + null0.args.get(1).text;
        }
        return null0.text + " = 0";
    }

    /** All atoms in the value, with repetitions (PC + 4 + 4 has 4 twice). */
    List<String> atome() {
        List<String> s = new ArrayList<>(summanden);
        for (FsmWert a : args) {
            s.addAll(a.atome());
        }
        return s;
    }

    /** Atoms of x that do not occur (as often) in y, without repetition. */
    static Set<String> ohne(List<String> x, List<String> y) {
        List<String> rest = new ArrayList<>(y);
        Set<String> out = new LinkedHashSet<>();
        for (String a : x) {
            if (!rest.remove(a)) {
                out.add(a);
            }
        }
        return out;
    }

    /** This value and all partial values (operands, addresses), as key. */
    void teile(Set<String> ziel) {
        if (!bekannt()) {
            return;
        }
        ziel.add(key);
        for (FsmWert a : args) {
            a.teile(ziel);
        }
    }

    /** Value in {@link Datapath} notation ("4+pc", "M[imm+rs1]"). */
    static FsmWert ausDatapath(String v) {
        if (v == null) {
            return null;
        }
        if (v.startsWith("M[")) {
            return mem(ausDatapath(v.substring(2, v.length() - 1)));
        }
        List<String> atome = new ArrayList<>();
        for (String a : v.split("\\+")) {
            atome.add(atom(a).key);
        }
        return summe(atome);
    }

    /** For sentences: "rs1 + imm" or "unbestimmt (?)". */
    String satz() {
        return bekannt() ? text : "unbestimmt (?)";
    }

    @Override
    public String toString() {
        return key;
    }
}
