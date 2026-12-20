package de.ro.testat.fsm;

import de.ro.testat.exercise.cpu.Datapath;
import de.ro.testat.exercise.cpu.NewInstructionFsm;
import de.ro.testat.fsm.FsmBefehl.Gruppe;
import de.ro.testat.fsm.FsmBefehl.Ziel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Instructions for the FSM trainer: lecture control unit, mehrtakt-neu catalogue (new entries there appear
 * here automatically) and custom instructions from building blocks.
 */
public final class FsmKatalog {

    /** Id prefix of custom instructions: "eigen:rd,pc,mem". */
    public static final String EIGEN = "eigen:";

    private static List<FsmBefehl> befehle;
    private static final Map<String, FsmBefehl> EIGENE = new HashMap<>();

    private FsmKatalog() {
    }

    /** Lecture instructions first, then mehrtakt-neu. */
    public static synchronized List<FsmBefehl> befehle() {
        if (befehle == null) {
            List<FsmBefehl> alle = new ArrayList<>(standard());
            for (NewInstructionFsm.Instr ins : NewInstructionFsm.CATALOG) {
                Datapath.Goal g = ins.goal();
                alle.add(new FsmBefehl(ins.mnemonic(), Gruppe.NEU, ins.syntax(), ins.format(), ins.format().charAt(0), null,
                        new Ziel(FsmWert.ausDatapath(g.rd()), FsmWert.ausDatapath(g.pc()), FsmWert.ausDatapath(g.memAddr()),
                                FsmWert.ausDatapath(g.memVal())), 0));
            }
            List<FsmBefehl> fertig = new ArrayList<>();
            for (FsmBefehl b : alle) {
                int n = FsmSuche.minimaleZustaende(b);
                if (n > 0) {
                    fertig.add(b.mitZustaenden(n));
                }
            }
            befehle = List.copyOf(fertig);
        }
        return befehle;
    }

    /** Lecture control unit: lw, sw, R type, I type (ALU), beq, jal. */
    private static List<FsmBefehl> standard() {
        FsmWert rs1 = FsmWert.atom("rs1"), rs2 = FsmWert.atom("rs2"), imm = FsmWert.atom("imm");
        FsmWert adr = FsmWert.alu("add", rs1, imm);
        List<FsmBefehl> l = new ArrayList<>();
        // lw/sw: funct3 = 010 -> with ALUOp = 10 the ALU decoder would choose slt
        l.add(standard("lw", "lw rd, imm(rs1)", 'I', "slt", new Ziel(FsmWert.mem(adr), null, null, null)));
        l.add(standard("sw", "sw rs2, imm(rs1)", 'S', "slt", new Ziel(null, null, adr, rs2)));
        for (String op : List.of("add", "sub", "and", "or", "slt", "mul")) {
            l.add(standard(op, op + " rd, rs1, rs2", 'R', op, new Ziel(FsmWert.alu(op, rs1, rs2), null, null, null)));
        }
        for (String op : List.of("add", "and", "or", "slt")) {
            String m = op + "i";
            l.add(standard(m, m + " rd, rs1, imm", 'I', op, new Ziel(FsmWert.alu(op, rs1, imm), null, null, null)));
        }
        l.add(standard("beq", "beq rs1, rs2, label", 'B', null, new Ziel(null, beq(), null, null)));
        l.add(standard("jal", "jal rd, label", 'J', null, new Ziel(summe("pc", "4"), summe("pc", "imm"), null, null)));
        return l;
    }

    private static FsmBefehl standard(String id, String syntax, char typ, String funct, Ziel ziel) {
        return new FsmBefehl(id, Gruppe.STANDARD, syntax, typ + "-Typ", typ, funct, ziel, 0);
    }

    private static FsmWert summe(String x, String y) {
        return FsmWert.alu("add", FsmWert.atom(x), FsmWert.atom(y));
    }

    /** PC for beq: if rs1 = rs2 (rs1 - rs2 = 0) PC + imm, otherwise PC + 4. */
    private static FsmWert beq() {
        return FsmWert.wenn(FsmWert.alu("sub", FsmWert.atom("rs1"), FsmWert.atom("rs2")), summe("pc", "imm"), summe("pc", "4"));
    }

    public static Optional<FsmBefehl> befehl(String id) {
        for (FsmBefehl b : befehle()) {
            if (b.id().equals(id)) {
                return Optional.of(b);
            }
        }
        return Optional.empty();
    }

    /** Catalogue or custom instruction ("eigen:rd,pc,mem"); otherwise IllegalArgumentException with text. */
    public static FsmBefehl befehlOderFehler(String id) {
        if (id != null && id.startsWith(EIGEN)) {
            String[] t = id.substring(EIGEN.length()).split(",", -1);
            if (t.length != 3) {
                throw new IllegalArgumentException("Eigener Befehl: erwartet eigen:rd,pc,mem");
            }
            return eigenerBefehl(t[0], t[1], t[2]);
        }
        return befehl(id).orElseThrow(() -> new IllegalArgumentException("Unbekannter Befehl: " + id));
    }

    // --- Custom instruction from building blocks ---

    /** Building block: id, display text, value (null = no effect or PC + 4). */
    public record Baustein(String id, String text, FsmWert wert) {
    }

    /** What is written to rd. */
    public static List<Baustein> rdBausteine() {
        return List.of(
                new Baustein("-", "nichts", null),
                new Baustein("pc4", "PC + 4 (wie jal)", summe("pc", "4")),
                new Baustein("pcimm", "PC + imm (wie auipc)", summe("pc", "imm")),
                new Baustein("rs1imm", "rs1 + imm (wie addi)", summe("rs1", "imm")),
                new Baustein("rs1rs2", "rs1 + rs2 (wie add)", summe("rs1", "rs2")),
                new Baustein("m_rs1imm", "Mem[rs1 + imm] (wie lw)", FsmWert.mem(summe("rs1", "imm"))),
                new Baustein("m_rs1rs2", "Mem[rs1 + rs2]", FsmWert.mem(summe("rs1", "rs2"))),
                new Baustein("m_pcimm", "Mem[PC + imm]", FsmWert.mem(summe("pc", "imm"))),
                new Baustein("mm_rs1imm", "Mem[Mem[rs1 + imm]]", FsmWert.mem(FsmWert.mem(summe("rs1", "imm")))));
    }

    /** New PC. */
    public static List<Baustein> pcBausteine() {
        return List.of(
                new Baustein("pc4", "PC + 4 (kein Sprung)", null),
                new Baustein("pcimm", "PC + imm (wie jal)", summe("pc", "imm")),
                new Baustein("rs1imm", "rs1 + imm (wie jalr)", summe("rs1", "imm")),
                new Baustein("rs1rs2", "rs1 + rs2", summe("rs1", "rs2")),
                new Baustein("m_rs1imm", "Mem[rs1 + imm]", FsmWert.mem(summe("rs1", "imm"))),
                new Baustein("m_pcimm", "Mem[PC + imm]", FsmWert.mem(summe("pc", "imm"))),
                new Baustein("beq", "falls rs1 = rs2: PC + imm (wie beq)", beq()));
    }

    /** Address where rs2 is written. */
    public static List<Baustein> memBausteine() {
        return List.of(
                new Baustein("-", "nichts", null),
                new Baustein("rs1imm", "Mem[rs1 + imm] ← rs2 (wie sw)", summe("rs1", "imm")),
                new Baustein("pcimm", "Mem[PC + imm] ← rs2", summe("pc", "imm")),
                new Baustein("m_rs1imm", "Mem[Mem[rs1 + imm]] ← rs2", FsmWert.mem(summe("rs1", "imm"))));
    }

    private static Baustein baustein(List<Baustein> liste, String id, String was) {
        for (Baustein b : liste) {
            if (b.id().equals(id)) {
                return b;
            }
        }
        throw new IllegalArgumentException("Eigener Befehl: unbekannter Baustein für " + was + ": " + id);
    }

    /**
     * Custom instruction from three building blocks; the format follows from the fields used.
     *
     * @throws IllegalArgumentException with a text for students if no format fits, the datapath cannot
     *                                  produce the effect or a state needs more signals than fields
     */
    public static synchronized FsmBefehl eigenerBefehl(String rdId, String pcId, String memId) {
        String id = EIGEN + rdId + "," + pcId + "," + memId;
        FsmBefehl fertig = EIGENE.get(id);
        if (fertig != null) {
            return fertig;
        }
        FsmWert rd = baustein(rdBausteine(), rdId, "rd").wert();
        FsmWert pc = baustein(pcBausteine(), pcId, "PC").wert();
        FsmWert mem = baustein(memBausteine(), memId, "Speicher").wert();
        if (rd == null && pc == null && mem == null) {
            throw new IllegalArgumentException("Wählen Sie mindestens eine Wirkung (rd, PC oder Speicher).");
        }
        Ziel ziel = new Ziel(rd, pc, mem, mem == null ? null : FsmWert.atom("rs2"));
        Felder felder = Felder.aus(ziel);
        char typ = felder.format(ziel);
        FsmBefehl b = new FsmBefehl(id, Gruppe.EIGEN, "neu " + felder.operanden(ziel, typ), typ + "-Typ", typ, null, ziel, 0);
        int n = FsmSuche.minimaleZustaende(b);
        if (n == 0) {
            throw new IllegalArgumentException("Diese Wirkung schafft der Mehrtakt-Datenpfad nicht in höchstens "
                    + FsmTrainer.MAX_ZUSTAENDE + " Zuständen.");
        }
        b = b.mitZustaenden(n);
        if (new FsmSuche(b).loesung(n) == null) {
            throw new IllegalArgumentException("Diese Kombination bräuchte in einem Zustand mehr als " + FsmSignale.FELDER
                    + " Steuersignale – wählen Sie eine andere.");
        }
        EIGENE.put(id, b);
        return b;
    }

    /** Fields used by the effect (rs2 also as memory value). */
    private record Felder(boolean rs1, boolean rs2, boolean imm) {

        static Felder aus(Ziel z) {
            List<String> atome = new ArrayList<>();
            for (FsmWert w : new FsmWert[]{z.rd(), z.pc(), z.memAdr()}) {
                if (w != null) {
                    atome.addAll(w.atome());
                }
            }
            if (z.memAdr() != null) {
                atome.add("rs2");
            }
            return new Felder(atome.contains("rs1"), atome.contains("rs2"), atome.contains("imm"));
        }

        /** Format from the used fields; IllegalArgumentException with reason if none fits. */
        char format(Ziel z) {
            if (z.bedingterSprung() && z.rd() != null) {
                throw new IllegalArgumentException("Ein bedingter Sprung hat das B-Format – darin gibt es kein rd.");
            }
            if (z.rd() != null && rs2 && imm) {
                throw new IllegalArgumentException("Kein RISC-V-Format hat rd, rs2 und ein Immediate "
                        + "(R-Typ: kein Immediate, S- und B-Typ: kein rd).");
            }
            return z.bedingterSprung() ? 'B' : rs2 && imm ? 'S' : rs2 ? 'R' : rs1 ? 'I' : imm && z.pc() != null ? 'J' : 'U';
        }

        /** Operands in assembly notation, e.g. "rd, imm(rs1)". */
        String operanden(Ziel z, char typ) {
            String ziel = z.rd() != null ? "rd, " : "";
            return switch (typ) {
                case 'R' -> ziel + "rs1, rs2";
                case 'I' -> ziel + "imm(rs1)";
                case 'S' -> rs1 ? "rs2, imm(rs1)" : "rs2, imm";
                case 'B' -> "rs1, rs2, label";
                default -> ziel + "imm";
            };
        }
    }
}
