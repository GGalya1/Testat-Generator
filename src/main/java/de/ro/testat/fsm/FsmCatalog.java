package de.ro.testat.fsm;

import de.ro.testat.exercise.cpu.Datapath;
import de.ro.testat.exercise.cpu.NewInstructionFsm;
import de.ro.testat.fsm.FsmInstruction.Effect;
import de.ro.testat.fsm.FsmInstruction.Group;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Instructions for the FSM trainer: lecture control unit, mehrtakt-neu catalogue (new entries there appear
 * here automatically) and custom instructions from building blocks.
 */
public final class FsmCatalog {

    /** Id prefix of custom instructions: "eigen:rd,pc,mem". */
    public static final String EIGEN = "eigen:";

    private static List<FsmInstruction> befehle;
    private static final Map<String, FsmInstruction> EIGENE = new HashMap<>();

    private FsmCatalog() {
    }

    /** Lecture instructions first, then mehrtakt-neu. */
    public static synchronized List<FsmInstruction> befehle() {
        if (befehle == null) {
            List<FsmInstruction> alle = new ArrayList<>(standard());
            for (NewInstructionFsm.Instr ins : NewInstructionFsm.CATALOG) {
                Datapath.Goal g = ins.goal();
                alle.add(new FsmInstruction(ins.mnemonic(), Group.NEU, ins.syntax(), ins.format(), ins.format().charAt(0), null,
                        new Effect(FsmValue.ausDatapath(g.rd()), FsmValue.ausDatapath(g.pc()), FsmValue.ausDatapath(g.memAddr()),
                                FsmValue.ausDatapath(g.memVal())), 0));
            }
            List<FsmInstruction> fertig = new ArrayList<>();
            for (FsmInstruction b : alle) {
                int n = FsmSearch.minimaleZustaende(b);
                if (n > 0) {
                    fertig.add(b.mitZustaenden(n));
                }
            }
            befehle = List.copyOf(fertig);
        }
        return befehle;
    }

    /** Lecture control unit: lw, sw, R type, I type (ALU), beq, jal. */
    private static List<FsmInstruction> standard() {
        FsmValue rs1 = FsmValue.atom("rs1"), rs2 = FsmValue.atom("rs2"), imm = FsmValue.atom("imm");
        FsmValue adr = FsmValue.alu("add", rs1, imm);
        List<FsmInstruction> l = new ArrayList<>();
        // lw/sw: funct3 = 010 -> with ALUOp = 10 the ALU decoder would choose slt
        l.add(standard("lw", "lw rd, imm(rs1)", 'I', "slt", new Effect(FsmValue.mem(adr), null, null, null)));
        l.add(standard("sw", "sw rs2, imm(rs1)", 'S', "slt", new Effect(null, null, adr, rs2)));
        for (String op : List.of("add", "sub", "and", "or", "slt", "mul")) {
            l.add(standard(op, op + " rd, rs1, rs2", 'R', op, new Effect(FsmValue.alu(op, rs1, rs2), null, null, null)));
        }
        for (String op : List.of("add", "and", "or", "slt")) {
            String m = op + "i";
            l.add(standard(m, m + " rd, rs1, imm", 'I', op, new Effect(FsmValue.alu(op, rs1, imm), null, null, null)));
        }
        l.add(standard("beq", "beq rs1, rs2, label", 'B', null, new Effect(null, beq(), null, null)));
        l.add(standard("jal", "jal rd, label", 'J', null, new Effect(summe("pc", "4"), summe("pc", "imm"), null, null)));
        return l;
    }

    private static FsmInstruction standard(String id, String syntax, char typ, String funct, Effect ziel) {
        return new FsmInstruction(id, Group.STANDARD, syntax, typ + "-Typ", typ, funct, ziel, 0);
    }

    private static FsmValue summe(String x, String y) {
        return FsmValue.alu("add", FsmValue.atom(x), FsmValue.atom(y));
    }

    /** PC for beq: if rs1 = rs2 (rs1 - rs2 = 0) PC + imm, otherwise PC + 4. */
    private static FsmValue beq() {
        return FsmValue.wenn(FsmValue.alu("sub", FsmValue.atom("rs1"), FsmValue.atom("rs2")), summe("pc", "imm"), summe("pc", "4"));
    }

    public static Optional<FsmInstruction> befehl(String id) {
        for (FsmInstruction b : befehle()) {
            if (b.id().equals(id)) {
                return Optional.of(b);
            }
        }
        return Optional.empty();
    }

    /** Catalogue or custom instruction ("eigen:rd,pc,mem"); otherwise IllegalArgumentException with text. */
    public static FsmInstruction befehlOderFehler(String id) {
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
    public record BuildingBlock(String id, String text, FsmValue wert) {
    }

    /** What is written to rd. */
    public static List<BuildingBlock> rdBausteine() {
        return List.of(
                new BuildingBlock("-", "nichts", null),
                new BuildingBlock("pc4", "PC + 4 (wie jal)", summe("pc", "4")),
                new BuildingBlock("pcimm", "PC + imm", summe("pc", "imm")),
                new BuildingBlock("rs1imm", "rs1 + imm (wie addi)", summe("rs1", "imm")),
                new BuildingBlock("rs1rs2", "rs1 + rs2 (wie add)", summe("rs1", "rs2")),
                new BuildingBlock("m_rs1imm", "Mem[rs1 + imm] (wie lw)", FsmValue.mem(summe("rs1", "imm"))),
                new BuildingBlock("m_rs1rs2", "Mem[rs1 + rs2]", FsmValue.mem(summe("rs1", "rs2"))),
                new BuildingBlock("m_pcimm", "Mem[PC + imm]", FsmValue.mem(summe("pc", "imm"))),
                new BuildingBlock("mm_rs1imm", "Mem[Mem[rs1 + imm]]", FsmValue.mem(FsmValue.mem(summe("rs1", "imm")))));
    }

    /** New PC. */
    public static List<BuildingBlock> pcBausteine() {
        return List.of(
                new BuildingBlock("pc4", "PC + 4 (kein Sprung)", null),
                new BuildingBlock("pcimm", "PC + imm (wie jal)", summe("pc", "imm")),
                new BuildingBlock("rs1imm", "rs1 + imm (wie jalr)", summe("rs1", "imm")),
                new BuildingBlock("rs1rs2", "rs1 + rs2", summe("rs1", "rs2")),
                new BuildingBlock("m_rs1imm", "Mem[rs1 + imm]", FsmValue.mem(summe("rs1", "imm"))),
                new BuildingBlock("m_pcimm", "Mem[PC + imm]", FsmValue.mem(summe("pc", "imm"))),
                new BuildingBlock("beq", "falls rs1 = rs2: PC + imm (wie beq)", beq()));
    }

    /** Address where rs2 is written. */
    public static List<BuildingBlock> memBausteine() {
        return List.of(
                new BuildingBlock("-", "nichts", null),
                new BuildingBlock("rs1imm", "Mem[rs1 + imm] ← rs2 (wie sw)", summe("rs1", "imm")),
                new BuildingBlock("pcimm", "Mem[PC + imm] ← rs2", summe("pc", "imm")),
                new BuildingBlock("m_rs1imm", "Mem[Mem[rs1 + imm]] ← rs2", FsmValue.mem(summe("rs1", "imm"))));
    }

    private static BuildingBlock baustein(List<BuildingBlock> liste, String id, String was) {
        for (BuildingBlock b : liste) {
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
    public static synchronized FsmInstruction eigenerBefehl(String rdId, String pcId, String memId) {
        String id = EIGEN + rdId + "," + pcId + "," + memId;
        FsmInstruction fertig = EIGENE.get(id);
        if (fertig != null) {
            return fertig;
        }
        FsmValue rd = baustein(rdBausteine(), rdId, "rd").wert();
        FsmValue pc = baustein(pcBausteine(), pcId, "PC").wert();
        FsmValue mem = baustein(memBausteine(), memId, "Speicher").wert();
        if (rd == null && pc == null && mem == null) {
            throw new IllegalArgumentException("Wählen Sie mindestens eine Wirkung (rd, PC oder Speicher).");
        }
        Effect ziel = new Effect(rd, pc, mem, mem == null ? null : FsmValue.atom("rs2"));
        Fields felder = Fields.aus(ziel);
        char typ = felder.format(ziel);
        FsmInstruction b = new FsmInstruction(id, Group.EIGEN, "neu " + felder.operanden(ziel, typ), typ + "-Typ", typ, null, ziel, 0);
        int n = FsmSearch.minimaleZustaende(b);
        if (n == 0) {
            throw new IllegalArgumentException("Diese Wirkung schafft der Mehrtakt-Datenpfad nicht in höchstens "
                    + FsmTrainer.MAX_ZUSTAENDE + " Zuständen.");
        }
        b = b.mitZustaenden(n);
        if (new FsmSearch(b).loesung(n) == null) {
            throw new IllegalArgumentException("Diese Kombination bräuchte in einem Zustand mehr als " + FsmSignals.FELDER
                    + " Steuersignale – wählen Sie eine andere.");
        }
        EIGENE.put(id, b);
        return b;
    }

    /** Fields used by the effect (rs2 also as memory value). */
    private record Fields(boolean rs1, boolean rs2, boolean imm) {

        static Fields aus(Effect z) {
            List<String> atome = new ArrayList<>();
            for (FsmValue w : new FsmValue[]{z.rd(), z.pc(), z.memAdr()}) {
                if (w != null) {
                    atome.addAll(w.atome());
                }
            }
            if (z.memAdr() != null) {
                atome.add("rs2");
            }
            return new Fields(atome.contains("rs1"), atome.contains("rs2"), atome.contains("imm"));
        }

        /**
         * Format from the used fields; IllegalArgumentException with reason if none fits. No U type: the extend unit
         * of the lecture has no case for it.
         */
        char format(Effect z) {
            if (z.bedingterSprung() && z.rd() != null) {
                throw new IllegalArgumentException("Ein bedingter Sprung hat das B-Format – darin gibt es kein rd.");
            }
            if (z.rd() != null && rs2 && imm) {
                throw new IllegalArgumentException("Kein RISC-V-Format hat rd, rs2 und ein Immediate "
                        + "(R-Typ: kein Immediate, S- und B-Typ: kein rd).");
            }
            return z.bedingterSprung() ? 'B' : rs2 && imm ? 'S' : rs2 ? 'R' : !rs1 && imm && z.pc() != null ? 'J' : 'I';
        }

        /** Operands in assembly notation, e.g. "rd, imm(rs1)". */
        String operanden(Effect z, char typ) {
            String ziel = z.rd() != null ? "rd, " : "";
            return switch (typ) {
                case 'R' -> ziel + "rs1, rs2";
                case 'I' -> ziel + (rs1 ? "imm(rs1)" : "imm");
                case 'S' -> rs1 ? "rs2, imm(rs1)" : "rs2, imm";
                case 'B' -> "rs1, rs2, label";
                default -> ziel + "imm";
            };
        }
    }
}
