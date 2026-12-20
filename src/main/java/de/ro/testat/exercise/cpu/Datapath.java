package de.ro.testat.exercise.cpu;

import de.ro.testat.util.JdkRandom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Symbolic model of the multicycle datapath (Harris &amp; Harris). Per cycle: one ALU operation, one memory
 * access, one register write; the ALU result may only go to the PC in the same cycle (else via ALUOut).
 *
 * <p>Sources: [HH21, ch. 7]. See SOURCES.md.
 */
public final class Datapath {

    enum SrcA {
        PC("00"), OLDPC("01"), A("10");
        final String code;

        SrcA(String code) {
            this.code = code;
        }
    }

    enum SrcB {
        WD("00"), IMM("01"), FOUR("10");
        final String code;

        SrcB(String code) {
            this.code = code;
        }
    }

    enum Res {
        ALUOUT("00"), DATA("01"), ALURESULT("10");
        final String code;

        Res(String code) {
            this.code = code;
        }
    }

    /** One cycle: ALU sources (null = ALU unused), Result source (null = unused) and what happens with Result. */
    record Step(SrcA a, SrcB b, Res res, boolean read, boolean regWrite, boolean pcUpdate, boolean memWrite) {

        /** Control signals in lecture notation (unnamed = 0 or don't care). */
        List<String> signals() {
            List<String> s = new ArrayList<>();
            if (a != null) {
                s.add("ALUSrcA = " + a.code);
                s.add("ALUSrcB = " + b.code);
                s.add("ALUOp = 00");
            }
            if (res != null) {
                s.add("ResultSrc = " + res.code);
            }
            if (read || memWrite) {
                s.add("AdrSrc = 1");
            }
            if (memWrite) {
                s.add("MemWrite");
            }
            if (regWrite) {
                s.add("RegWrite");
            }
            if (pcUpdate) {
                s.add("PCUpdate");
            }
            return s;
        }
    }

    /**
     * Effect of an instruction, symbolic: sums of pc, rs1, rs2, imm, 4 ("pc+4") or memory contents
     * ("M[rs1+imm]"). pc = address of the instruction (OldPC). null = no effect.
     */
    public record Goal(String rd, String pc, String memAddr, String memVal) {
        public Goal {
            rd = canon(rd);
            pc = canon(pc);
            memAddr = canon(memAddr);
            memVal = canon(memVal);
        }
    }

    // --- Symbolic values ---

    static final String UNKNOWN = "?";

    static String canon(String v) {
        if (v == null) {
            return null;
        }
        v = v.replace(" ", "");
        if (v.startsWith("M[")) {
            return "M[" + canon(v.substring(2, v.length() - 1)) + "]";
        }
        String[] atoms = v.split("\\+");
        Arrays.sort(atoms);
        return String.join("+", atoms);
    }

    static boolean isSum(String v) {
        return !v.equals(UNKNOWN) && !v.startsWith("M[");
    }

    static String add(String x, String y) {
        return isSum(x) && isSum(y) ? canon(x + "+" + y) : UNKNOWN;
    }

    static String mem(String x) {
        return x.equals(UNKNOWN) ? UNKNOWN : "M[" + x + "]";
    }

    /** Register state (symbolic) and effects already done. */
    record Sym(String pcReg, String aluOut, String data, String a, String wd,
               boolean rdDone, boolean pcDone, boolean memDone) {
    }

    /** After S0 (Fetch) and S1 (Decode): PC = pc+4, ALUOut = pc+imm, A = rs1, WriteData = rs2. */
    static Sym afterDecode() {
        return new Sym("4+pc", "imm+pc", UNKNOWN, "rs1", "rs2", false, false, false);
    }

    // --- Search ---

    /**
     * All shortest control sequences after Decode (empty if none up to maxSteps). Iterative deepening;
     * only steps that compute parts of the goal are tried.
     *
     * <p>Sources: [Korf85]. See SOURCES.md.
     */
    static List<List<Step>> shortest(Goal g, int maxSteps) {
        Set<String> sums = new LinkedHashSet<>();
        Set<String> mems = new LinkedHashSet<>();
        for (String v : new String[]{g.rd(), g.pc(), g.memAddr(), g.memVal()}) {
            collect(v, sums, mems);
        }
        for (int d = 1; d <= maxSteps; d++) {
            List<List<Step>> out = new ArrayList<>();
            dfs(afterDecode(), g, d, new ArrayList<>(), out, sums, mems);
            if (!out.isEmpty()) {
                return out;
            }
        }
        return List.of();
    }

    private static void collect(String v, Set<String> sums, Set<String> mems) {
        if (v == null) {
            return;
        }
        if (v.startsWith("M[")) {
            mems.add(v);
            collect(v.substring(2, v.length() - 1), sums, mems);
        } else {
            sums.add(v);
        }
    }

    private static boolean done(Sym s, Goal g) {
        return (g.rd() == null || s.rdDone()) && (g.pc() == null || s.pcDone()) && (g.memAddr() == null || s.memDone());
    }

    private static void dfs(Sym s, Goal g, int left, List<Step> path, List<List<Step>> out, Set<String> sums, Set<String> mems) {
        if (done(s, g)) {
            out.add(List.copyOf(path));
            return;
        }
        if (left == 0) {
            return;
        }
        for (Step st : options(s, g, sums, mems)) {
            path.add(st);
            dfs(apply(s, st), g, left - 1, path, out, sums, mems);
            path.remove(path.size() - 1);
        }
    }

    static String valA(Sym s, SrcA a) {
        return switch (a) {
            case PC -> s.pcReg();
            case OLDPC -> "pc";
            case A -> s.a();
        };
    }

    static String valB(Sym s, SrcB b) {
        return switch (b) {
            case WD -> s.wd();
            case IMM -> "imm";
            case FOUR -> "4";
        };
    }

    /** Sensible cycles: the ALU only computes needed sums, Result is only used for matching effects. */
    static List<Step> options(Sym s, Goal g, Set<String> sums, Set<String> mems) {
        List<Step> out = new ArrayList<>();
        List<SrcA> as = new ArrayList<>(Arrays.asList(SrcA.values()));
        as.add(0, null);
        for (SrcA a : as) {
            for (SrcB b : a == null ? new SrcB[]{null} : SrcB.values()) {
                String alu = a == null ? UNKNOWN : add(valA(s, a), valB(s, b));
                if (a != null && !sums.contains(alu)) {
                    continue;
                }
                for (Res res : new Res[]{null, Res.ALUOUT, Res.DATA, Res.ALURESULT}) {
                    if (res == null) {
                        if (a != null) {
                            out.add(new Step(a, b, null, false, false, false, false));
                        }
                        continue;
                    }
                    if (res == Res.ALURESULT && a == null) {
                        continue;
                    }
                    String r = switch (res) {
                        case ALUOUT -> s.aluOut();
                        case DATA -> s.data();
                        case ALURESULT -> alu;
                    };
                    if (r.equals(UNKNOWN)) {
                        continue;
                    }
                    boolean viaReg = res != Res.ALURESULT; // ALU result only directly into the PC
                    boolean canRead = viaReg && mems.contains(mem(r));
                    boolean canReg = viaReg && g.rd() != null && !s.rdDone() && g.rd().equals(r);
                    boolean canPc = g.pc() != null && !s.pcDone() && g.pc().equals(r);
                    boolean canMem = viaReg && g.memAddr() != null && !s.memDone() && g.memAddr().equals(r)
                            && g.memVal().equals(s.wd());
                    for (int m = 1; m < 16; m++) {
                        boolean rd = (m & 1) != 0, rw = (m & 2) != 0, pu = (m & 4) != 0, mw = (m & 8) != 0;
                        if ((rd && !canRead) || (rw && !canReg) || (pu && !canPc) || (mw && !canMem) || (rd && mw)) {
                            continue;
                        }
                        out.add(new Step(a, b, res, rd, rw, pu, mw));
                    }
                }
            }
        }
        return out;
    }

    static Sym apply(Sym s, Step st) {
        String alu = st.a() == null ? UNKNOWN : add(valA(s, st.a()), valB(s, st.b()));
        String r = st.res() == null ? UNKNOWN : switch (st.res()) {
            case ALUOUT -> s.aluOut();
            case DATA -> s.data();
            case ALURESULT -> alu;
        };
        boolean w = st.regWrite();
        return new Sym(st.pcUpdate() ? r : s.pcReg(), alu, st.read() ? mem(r) : UNKNOWN,
                w ? UNKNOWN : s.a(), w ? UNKNOWN : s.wd(),
                s.rdDone() || w, s.pcDone() || st.pcUpdate(), s.memDone() || st.memWrite());
    }

    /** Effect of one cycle as register transfer, e.g. "ALUOut &lt;- rs1 + imm" (LaTeX). */
    static List<String> effects(Sym s, Step st) {
        List<String> e = new ArrayList<>();
        String alu = st.a() == null ? UNKNOWN : add(valA(s, st.a()), valB(s, st.b()));
        String r = st.res() == null ? UNKNOWN : switch (st.res()) {
            case ALUOUT -> s.aluOut();
            case DATA -> s.data();
            case ALURESULT -> alu;
        };
        if (st.read()) {
            e.add("Data $\\leftarrow$ " + tex(mem(r)));
        }
        if (st.memWrite()) {
            e.add(tex(mem(r)) + " $\\leftarrow$ rs2");
        }
        if (st.regWrite()) {
            e.add("rd $\\leftarrow$ " + tex(r));
        }
        if (st.pcUpdate()) {
            e.add("PC $\\leftarrow$ " + tex(r) + (st.res() == Res.ALURESULT ? " (direkt aus der ALU)" : ""));
        }
        if (st.a() != null && st.res() != Res.ALURESULT) {
            e.add("ALUOut $\\leftarrow$ " + tex(alu));
        }
        return e;
    }

    private static final List<String> ORDER = List.of("pc", "rs1", "rs2", "imm", "4");

    /** Readable symbolic value: "M[imm+rs1]" -&gt; "Mem[rs1 + imm]", pc -&gt; PC. */
    static String tex(String v) {
        if (v == null || v.equals(UNKNOWN)) {
            return "?";
        }
        if (v.startsWith("M[")) {
            return "Mem[" + tex(v.substring(2, v.length() - 1)) + "]";
        }
        return Arrays.stream(v.split("\\+"))
                .sorted((x, y) -> Integer.compare(ORDER.indexOf(x), ORDER.indexOf(y)))
                .map(x -> x.equals("pc") ? "PC" : x)
                .collect(Collectors.joining(" + "));
    }

    // --- Concrete simulation (self-check) ---

    /** Runs Fetch, Decode and the sequence with concrete numbers and compares with the effect. */
    static boolean simulate(Goal g, List<Step> steps, long seed) {
        Random r = new JdkRandom(seed);
        int pc = 4 * r.nextInt(1 << 16);
        int rs1 = r.nextInt();
        int rs2 = r.nextInt();
        int imm = r.nextInt(4096) - 2048;
        Map<Integer, Integer> memory = new HashMap<>();
        long salt = r.nextLong();
        java.util.function.IntUnaryOperator initial = adr -> (int) ((adr * 0x9E3779B97F4A7C15L) ^ salt);

        // state after Fetch (PC = PC + 4) and Decode (ALUOut = OldPC + ImmExt)
        int pcReg = pc + 4;
        int aluOut = pc + imm;
        int data = r.nextInt();
        int a = rs1;
        int wd = rs2;
        Integer rdVal = null;
        Map<Integer, Integer> writes = new HashMap<>();
        for (Step st : steps) {
            int srcA = st.a() == null ? r.nextInt() : switch (st.a()) {
                case PC -> pcReg;
                case OLDPC -> pc;
                case A -> a;
            };
            int srcB = st.b() == null ? r.nextInt() : switch (st.b()) {
                case WD -> wd;
                case IMM -> imm;
                case FOUR -> 4;
            };
            int aluRes = st.a() == null ? r.nextInt() : srcA + srcB;
            int result = st.res() == null ? r.nextInt() : switch (st.res()) {
                case ALUOUT -> aluOut;
                case DATA -> data;
                case ALURESULT -> aluRes;
            };
            int adr = st.read() || st.memWrite() ? result : pcReg;
            int readVal = memory.getOrDefault(adr, initial.applyAsInt(adr));
            // clock edge
            if (st.memWrite()) {
                memory.put(adr, wd);
                writes.put(adr, wd);
            }
            if (st.regWrite()) {
                rdVal = result;
            }
            if (st.pcUpdate()) {
                pcReg = result;
            }
            aluOut = aluRes;
            data = readVal;
            a = rs1;
            wd = rs2;
        }
        Map<String, Integer> atoms = Map.of("pc", pc, "rs1", rs1, "rs2", rs2, "imm", imm, "4", 4);
        java.util.function.Function<String, Integer> eval = new java.util.function.Function<>() {
            @Override
            public Integer apply(String v) {
                if (v.startsWith("M[")) {
                    return initial.applyAsInt(apply(v.substring(2, v.length() - 1)));
                }
                return Arrays.stream(v.split("\\+")).mapToInt(atoms::get).sum();
            }
        };
        Integer expRd = g.rd() == null ? null : eval.apply(g.rd());
        int expPc = g.pc() == null ? pc + 4 : eval.apply(g.pc());
        Map<Integer, Integer> expWrites = g.memAddr() == null ? Map.of()
                : Map.of(eval.apply(g.memAddr()), eval.apply(g.memVal()));
        return Objects.equals(expRd, rdVal) && expPc == pcReg && expWrites.equals(writes);
    }
}
