package de.ro.testat.runner;

import de.ro.testat.runner.RiscvParser.Instruction;
import de.ro.testat.runner.RiscvParser.Program;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Runs a parsed RISC-V program from {@link Program#start}. Initial values as in RARS (sp = 0x7FFFEFFC,
 * gp = 0x10008000, rest 0).
 * Ends at the last line, ret/jump to 0, ecall 10/93 or the step limit.
 *
 * <p>Sources: [RV-Unpriv], [RARS], [RARS-Ecalls], [MARS06]. See SOURCES.md.
 */
public final class RiscvMachine {

    public static final int SP_START = 0x7FFF_EFFC;
    public static final int GP_START = 0x1000_8000;

    /** Result of a run. aufrufe and konventionsfehler are only counted with {@link #runMitKonvention}. */
    public record Result(int[] start, int[] ende, Map<Integer, Integer> geschrieben, String ausgabe,
                           int schritte, String endeGrund, boolean abgebrochen, List<Message> meldungen,
                           List<Step> trace, int aufrufe, int konventionsfehler) {
    }

    /** One executed instruction with everything it changed. */
    public record Step(int adresse, int zeile, String befehl, List<Change> aenderungen) {
    }

    /** Changed register ("t0") or memory cell ("Mem[0x10008000]"). */
    public record Change(String ziel, int alt, int neu) {
    }

    private final Program p;
    private final int[] x = new int[32];
    private final Map<Integer, Byte> mem = new HashMap<>();
    private final Set<Integer> geschriebeneWorte = new LinkedHashSet<>();
    private final StringBuilder ausgabe = new StringBuilder();
    private final List<Message> meldungen = new ArrayList<>();
    private final List<Step> trace = new ArrayList<>();
    private final int traceMax;
    /** Memory written by the current instruction (for the trace), otherwise null. */
    private Change gespeichert;
    private int hinweiseLesen;

    private RiscvMachine(Program p, int traceMax) {
        this.p = p;
        this.traceMax = traceMax;
        mem.putAll(p.daten());
        x[2] = SP_START;
        x[3] = GP_START;
    }

    public static Result run(Program p, int maxSchritte, int traceMax) {
        RiscvMachine m = new RiscvMachine(p, traceMax);
        m.calls = new CallTracker(p, m.x, true);
        return m.lauf(maxSchritte);
    }

    /**
     * Like {@link #run(Program, int, int)} and checks the calling convention (--streng); violations are
     * reported with line. Registers are not changed (unlike {@link #runStreng}).
     */
    public static Result runMitKonvention(Program p, int maxSchritte, int traceMax) {
        RiscvMachine m = new RiscvMachine(p, traceMax);
        m.calls = new CallTracker(p, m.x, false);
        m.konvention = new CallingConvention(p, m.x, m.calls, m.meldungen);
        return m.lauf(maxSchritte);
    }

    /** With initial values for single registers (register number -&gt; value). */
    public static Result run(Program p, int maxSchritte, Map<Integer, Integer> startwerte) {
        RiscvMachine m = new RiscvMachine(p, 0);
        startwerte.forEach((r, v) -> m.x[r] = v);
        return m.lauf(maxSchritte);
    }

    /** Stops before instruction befehl is executed for the mal-th time (breakpoint). */
    public static Result runBis(Program p, int maxSchritte, Map<Integer, Integer> startwerte, int befehl, int mal) {
        RiscvMachine m = new RiscvMachine(p, 0);
        startwerte.forEach((r, v) -> m.x[r] = v);
        m.halt = befehl;
        m.haltMal = mal;
        return m.lauf(maxSchritte);
    }

    private int halt = -1;
    private int haltMal;
    private java.util.Random streng;

    /**
     * Strict mode: on every return (jalr zero, 0(ra)) t0-t6 and a1-a7 are overwritten with random values,
     * so a caller relying on them gets a wrong result.
     */
    public static Result runStreng(Program p, int maxSchritte, Map<Integer, Integer> startwerte, long seed) {
        RiscvMachine m = new RiscvMachine(p, 0);
        startwerte.forEach((r, v) -> m.x[r] = v);
        m.streng = new de.ro.testat.util.JdkRandom(seed); // not java.util.Random: different sequence in the browser
        return m.lauf(maxSchritte);
    }

    private List<int[]> zugriffe;

    /** Runs the program and returns all data memory accesses as {address, 0 = read / 1 = write} (cache exercises). */
    public static List<int[]> speicherzugriffe(Program p, int maxSchritte) {
        RiscvMachine m = new RiscvMachine(p, 0);
        m.zugriffe = new ArrayList<>();
        Result e = m.lauf(maxSchritte);
        if (e.abgebrochen()) {
            throw new IllegalStateException("Programm bricht ab: " + e.meldungen());
        }
        return m.zugriffe;
    }

    /** t0-t6 and a1-a7: may be changed by a function (a0 = return value). */
    static final int[] FLUECHTIG = {5, 6, 7, 28, 29, 30, 31, 11, 12, 13, 14, 15, 16, 17};

    /** Calling-convention check (runMitKonvention only), otherwise null. */
    private CallingConvention konvention;

    /** Explains a return to a wrong place; null for runs of the exercises. */
    private CallTracker calls;

    private Result lauf(int maxSchritte) {
        int[] start = x.clone();
        List<Instruction> b = p.befehle();
        int pc = p.start();
        int schritte = 0;
        String grund = "Programmende erreicht";
        boolean abbruch = false;
        while (pc >= 0 && pc < b.size()) {
            if (schritte >= maxSchritte) {
                grund = "abgebrochen, vermutlich Endlosschleife";
                abbruch = true;
                Message erklaerung = calls == null ? null : calls.stepLimit();
                meldungen.add(erklaerung != null ? erklaerung
                        : Message.fehler(b.get(pc).zeile(), "Schrittlimit erreicht (Endlosschleife?), zuletzt hier"));
                calls = null; // no second message with the same reason
                break;
            }
            if (pc == halt && --haltMal == 0) {
                grund = "Haltepunkt";
                break;
            }
            Instruction i = b.get(pc);
            aktuelleZeile = i.zeile();
            schritte++;
            int[] vorher = traceMax > trace.size() ? x.clone() : null;
            gespeichert = null;
            int next;
            try {
                next = schritt(i, pc);
            } catch (RuntimeError f) {
                Message erklaerung = calls != null && i.op() == RiscvParser.Op.JALR ? calls.badJump(f.getMessage()) : null;
                meldungen.add(erklaerung != null ? erklaerung : Message.fehler(i.zeile(), f.getMessage()));
                calls = erklaerung != null ? null : calls; // no second message with the same reason
                grund = "Laufzeitfehler in Zeile " + i.zeile();
                abbruch = true;
                break;
            }
            if (vorher != null) {
                trace.add(new Step(adresse(pc), i.zeile(), i.text(), aenderungen(vorher)));
            }
            if (next == ENDE_ECALL) {
                grund = "Programmende durch ecall (Exit)";
                break;
            }
            if (next == ENDE_RET) {
                grund = "Programmende durch Sprung nach Adresse 0 (ret aus dem Hauptprogramm)";
                break;
            }
            if (calls != null) {
                calls.after(i, pc, next);
            }
            pc = next;
        }
        if (konvention != null && calls != null && calls.lostValue() != null) {
            konvention.lostValue(calls.lostValue());
        }
        if (calls != null && calls.hint() != null) {
            meldungen.add(0, calls.hint()); // the reason before what follows from it
        }
        List<int[]> aufzeichnung = zugriffe;
        zugriffe = null;
        Map<Integer, Integer> worte = new TreeMap<>();
        for (int adr : geschriebeneWorte) {
            worte.put(adr, lade(adr, 4, false));
        }
        zugriffe = aufzeichnung;
        return new Result(start, x.clone(), worte, ausgabe.toString(), schritte, grund, abbruch, meldungen, trace,
                konvention == null ? 0 : konvention.aufrufe(), konvention == null ? 0 : konvention.verstoesse());
    }

    private static final int ENDE_ECALL = -2;
    private static final int ENDE_RET = -3;

    static final class RuntimeError extends RuntimeException {
        RuntimeError(String text) {
            super(text);
        }
    }

    private int adresse(int index) {
        return p.adresse(index);
    }

    /** Executes one instruction, returns the next instruction index. */
    private int schritt(Instruction i, int pc) {
        if (konvention != null) {
            konvention.vorDemBefehl(i);
        }
        if (calls != null) {
            calls.before(i);
        }
        int a = x[i.rs1()], c = x[i.rs2()], imm = i.imm();
        int next = pc + 1;
        switch (i.op()) {
            case ADD -> set(i.rd(), a + c);
            case SUB -> set(i.rd(), a - c);
            case AND -> set(i.rd(), a & c);
            case OR -> set(i.rd(), a | c);
            case XOR -> set(i.rd(), a ^ c);
            case SLL -> set(i.rd(), a << (c & 31));
            case SRL -> set(i.rd(), a >>> (c & 31));
            case SRA -> set(i.rd(), a >> (c & 31));
            case SLT -> set(i.rd(), a < c ? 1 : 0);
            case SLTU -> set(i.rd(), Integer.compareUnsigned(a, c) < 0 ? 1 : 0);
            case MUL -> set(i.rd(), a * c);
            case MULH -> set(i.rd(), (int) (((long) a * (long) c) >> 32));
            case MULHU -> set(i.rd(), (int) ((Integer.toUnsignedLong(a) * Integer.toUnsignedLong(c)) >>> 32));
            case MULHSU -> set(i.rd(), (int) (((long) a * Integer.toUnsignedLong(c)) >> 32));
            // division by zero and overflow as in [RV-M], See SOURCES.md.
            case DIV -> {
                if (c == 0) {
                    hinweisNullDivision(i);
                }
                set(i.rd(), c == 0 ? -1 : (a == Integer.MIN_VALUE && c == -1 ? a : a / c));
            }
            case DIVU -> {
                if (c == 0) {
                    hinweisNullDivision(i);
                }
                set(i.rd(), c == 0 ? -1 : Integer.divideUnsigned(a, c));
            }
            case REM -> {
                if (c == 0) {
                    hinweisNullDivision(i);
                }
                set(i.rd(), c == 0 ? a : (a == Integer.MIN_VALUE && c == -1 ? 0 : a % c));
            }
            case REMU -> {
                if (c == 0) {
                    hinweisNullDivision(i);
                }
                set(i.rd(), c == 0 ? a : Integer.remainderUnsigned(a, c));
            }
            case ADDI -> set(i.rd(), a + imm);
            case ANDI -> set(i.rd(), a & imm);
            case ORI -> set(i.rd(), a | imm);
            case XORI -> set(i.rd(), a ^ imm);
            case SLTI -> set(i.rd(), a < imm ? 1 : 0);
            case SLTIU -> set(i.rd(), Integer.compareUnsigned(a, imm) < 0 ? 1 : 0);
            case SLLI -> set(i.rd(), a << imm);
            case SRLI -> set(i.rd(), a >>> imm);
            case SRAI -> set(i.rd(), a >> imm);
            case LUI -> set(i.rd(), imm << 12);
            case AUIPC -> set(i.rd(), adresse(pc) + (imm << 12));
            case LI, LA -> set(i.rd(), imm);
            case LB -> set(i.rd(), lade(a + imm, 1, true));
            case LBU -> set(i.rd(), lade(a + imm, 1, false));
            case LH -> set(i.rd(), lade(a + imm, 2, true));
            case LHU -> set(i.rd(), lade(a + imm, 2, false));
            case LW -> set(i.rd(), lade(a + imm, 4, false));
            case SB -> speichere(a + imm, c, 1);
            case SH -> speichere(a + imm, c, 2);
            case SW -> speichere(a + imm, c, 4);
            case BEQ -> next = a == c ? imm : next;
            case BNE -> next = a != c ? imm : next;
            case BLT -> next = a < c ? imm : next;
            case BGE -> next = a >= c ? imm : next;
            case BLTU -> next = Integer.compareUnsigned(a, c) < 0 ? imm : next;
            case BGEU -> next = Integer.compareUnsigned(a, c) >= 0 ? imm : next;
            case JAL -> {
                set(i.rd(), adresse(pc + 1));
                next = imm;
                if (konvention != null && i.rd() == 1) {
                    konvention.aufruf(i, adresse(pc + 1), adresse(imm));
                }
            }
            case JALR -> {
                int ziel = (a + imm) & ~1;
                set(i.rd(), adresse(pc + 1));
                if (konvention != null && i.rd() == 1) {
                    konvention.aufruf(i, adresse(pc + 1), ziel);
                } else if (konvention != null && i.rd() == 0 && i.rs1() == 1) {
                    konvention.ruecksprung(i, ziel);
                }
                if (calls != null && i.rd() == 0) {
                    calls.jumpBack(i, ziel);
                }
                next = sprungziel(ziel);
                if (streng != null && i.rd() == 0 && i.rs1() == 1) {
                    for (int r : FLUECHTIG) {
                        x[r] = streng.nextInt();
                    }
                }
            }
            case ECALL -> next = ecall(next);
        }
        return next;
    }

    private int sprungziel(int ziel) {
        if (ziel == 0) {
            return ENDE_RET;
        }
        int index = p.index(ziel);
        if (index < 0) {
            throw new RuntimeError(String.format("Sprung an ungültige Adresse 0x%08X (kein Befehl dort)", ziel));
        }
        return index;
    }

    private int ecall(int next) {
        int a7 = x[17], a0 = x[10];
        switch (a7) {
            case 1 -> ausgabe.append(a0);
            case 4 -> {
                int adr = a0;
                for (int n = 0; n < 10_000; n++) {
                    byte ch = mem.getOrDefault(adr++, (byte) 0);
                    if (ch == 0) {
                        break;
                    }
                    ausgabe.append((char) (ch & 0xFF));
                }
            }
            case 11 -> ausgabe.append((char) (a0 & 0xFF));
            case 34 -> ausgabe.append(String.format("0x%08x", a0));
            case 35 -> ausgabe.append(CodeRunner.rechts(Integer.toBinaryString(a0), 32).replace(' ', '0'));
            case 36 -> ausgabe.append(Integer.toUnsignedString(a0));
            case 10, 93 -> {
                return ENDE_ECALL;
            }
            default -> throw new RuntimeError("ecall mit a7 = " + a7 + " wird nicht unterstützt "
                    + "(möglich: 1 int ausgeben, 4 String, 11 Zeichen, 34 hex, 10 Ende)");
        }
        return next;
    }

    private void set(int rd, int v) {
        if (rd != 0) {
            x[rd] = v;
            if (konvention != null) {
                konvention.geschrieben(rd);
            }
        }
    }

    private int lade(int adr, int bytes, boolean vorzeichen) {
        if (adr % bytes != 0) {
            throw new RuntimeError(String.format("Nicht ausgerichteter Zugriff: Adresse 0x%08X ist kein Vielfaches von %d", adr, bytes));
        }
        if (zugriffe != null) {
            zugriffe.add(new int[]{adr, 0});
        }
        int v = 0;
        boolean bekannt = false;
        for (int k = 0; k < bytes; k++) {
            Byte by = mem.get(adr + k);
            bekannt |= by != null;
            v |= ((by == null ? 0 : by) & 0xFF) << (8 * k);
        }
        if (!bekannt && hinweiseLesen++ < 3 ) {
            hinweisLesen(adr);
        }
        if (vorzeichen && bytes < 4) {
            int s = 32 - 8 * bytes;
            v = (v << s) >> s;
        }
        return v;
    }

    private int aktuelleZeile;

    private void hinweisLesen(int adr) {
        meldungen.add(Message.hinweis(aktuelleZeile, String.format("Lesen von Adresse 0x%08X, an die nie geschrieben wurde (Wert 0)", adr)));
    }

    /** Lines that already have the division-by-zero hint (once per line in loops). */
    private final Set<Integer> nullDivisionGemeldet = new HashSet<>();

    private void hinweisNullDivision(Instruction i) {
        if (nullDivisionGemeldet.add(i.zeile())) {
            meldungen.add(Message.hinweis(i.zeile(), "Division durch 0 (RISC-V liefert dabei -1 bzw. den Dividenden als Rest)"));
        }
    }

    private void speichere(int adr, int v, int bytes) {
        if (adr % bytes != 0) {
            throw new RuntimeError(String.format("Nicht ausgerichteter Zugriff: Adresse 0x%08X ist kein Vielfaches von %d", adr, bytes));
        }
        if (zugriffe != null) {
            zugriffe.add(new int[]{adr, 1});
        }
        if (trace.size() < traceMax) {
            int alt = 0;
            for (int k = 0; k < bytes; k++) {
                alt |= (mem.getOrDefault(adr + k, (byte) 0) & 0xFF) << (8 * k);
            }
            // sb and sh: only the lower bits of the register are stored
            gespeichert = new Change("Mem[0x" + CodeRunner.hex8(adr) + "]", alt, bytes == 4 ? v : v & ((1 << 8 * bytes) - 1));
        }
        for (int k = 0; k < bytes; k++) {
            mem.put(adr + k, (byte) (v >>> (8 * k)));
        }
        geschriebeneWorte.add(adr & ~3);
    }

    /** Registers that differ from vorher, and the memory cell written by the instruction. */
    private List<Change> aenderungen(int[] vorher) {
        List<Change> liste = new ArrayList<>();
        for (int r = 1; r < 32; r++) {
            if (vorher[r] != x[r]) {
                liste.add(new Change(RiscvParser.ABI[r], vorher[r], x[r]));
            }
        }
        if (gespeichert != null) {
            liste.add(gespeichert);
        }
        return liste;
    }
}
