package de.ro.testat.fsm;

import de.ro.testat.exercise.cpu.NewInstructionFsm;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Instruction for the FSM trainer ({@link FsmTrainer}): format and effect.
 *
 * @param id        e.g. "lw", "jalm" or "eigen:rd,pc,mem"
 * @param typ       format: R, I, S, B, U or J
 * @param funct     ALU operation for ALUOp = 10 (from funct3/funct7), null = not fixed
 * @param zustaende minimal number of states after Decode
 */
public record FsmInstruction(String id, Group gruppe, String syntax, String format, char typ, String funct, Effect ziel,
                        int zustaende) {

    /** Origin of the instruction; the name appears in the JSON for the website. */
    public enum Group {
        /** Control unit of the lecture (S0-S10). */
        STANDARD("standard"),
        /** Catalogue of mehrtakt-neu ({@link NewInstructionFsm#CATALOG}). */
        NEU("neu"),
        /** Built from building blocks ({@link FsmCatalog#eigenerBefehl}). */
        EIGEN("eigen");

        private final String kennung;

        Group(String kennung) {
            this.kennung = kennung;
        }

        public String kennung() {
            return kennung;
        }
    }

    /** Effect: rd, PC (null = PC + 4 from Fetch), memory (address, value; null = no write). */
    public record Effect(FsmValue rd, FsmValue pc, FsmValue memAdr, FsmValue memWert) {

        /** PC at the end: the jump target, otherwise PC + 4 from Fetch. */
        FsmValue pcAmEnde() {
            return pc != null ? pc : FsmValue.alu("add", FsmValue.atom("pc"), FsmValue.atom("4"));
        }

        boolean bedingterSprung() {
            return pc != null && "wenn".equals(pc.op);
        }

        /** All partial values of the effect (key); only these are worth computing in the ALU. */
        Set<String> teile() {
            Set<String> s = new LinkedHashSet<>();
            for (FsmValue w : new FsmValue[]{rd, pc, memAdr, memWert}) {
                if (w != null) {
                    w.teile(s);
                }
            }
            return s;
        }
    }

    /** The same instruction with the minimal number of states. */
    FsmInstruction mitZustaenden(int n) {
        return new FsmInstruction(id, gruppe, syntax, format, typ, funct, ziel, n);
    }

    /**
     * rd is the result chosen by funct3/funct7 (R type and I type ALU, not lw). The FSM only sees the opcode, so these
     * instructions share their states with all others of the same type.
     */
    boolean rechnetNachFunct() {
        return funct != null && ziel.rd() != null
                && ziel.rd().gleich(FsmValue.alu(funct, FsmValue.atom("rs1"), FsmValue.atom(hatRs2() ? "rs2" : "imm")));
    }

    boolean hatRd() {
        return typ != 'S' && typ != 'B';
    }

    boolean hatRs1() {
        return typ == 'R' || typ == 'I' || typ == 'S' || typ == 'B';
    }

    boolean hatRs2() {
        return typ == 'R' || typ == 'S' || typ == 'B';
    }

    boolean hatImm() {
        return typ != 'R';
    }

    // name in a German sentence: "lw", or for custom instructions "der/diesen/diesem Befehl"

    String wer() {
        return gruppe == Group.EIGEN ? "der Befehl" : id;
    }

    String wen() {
        return gruppe == Group.EIGEN ? "diesen Befehl" : id;
    }

    String wem() {
        return gruppe == Group.EIGEN ? "diesem Befehl" : id;
    }

    /** Effect as text, e.g. "rd ← Mem[rs1 + imm]; PC ← PC + 4 (schon in Fetch)". */
    public String wirkung() {
        List<String> w = new ArrayList<>();
        if (ziel.rd() != null) {
            w.add("rd ← " + ziel.rd().text);
        }
        if (ziel.memAdr() != null) {
            w.add("Mem[" + ziel.memAdr().text + "] ← " + ziel.memWert().text);
        }
        if (ziel.pc() == null) {
            w.add("PC ← PC + 4 (schon in Fetch)");
        } else if (ziel.bedingterSprung()) {
            List<FsmValue> a = ziel.pc().args;
            w.add("falls " + FsmValue.bedingung(a.get(0)) + ": PC ← " + a.get(1).text + ", sonst PC ← " + a.get(2).text);
        } else {
            w.add("PC ← " + ziel.pc().text);
        }
        return String.join("; ", w);
    }
}
