package de.ro.testat.fsm;

import de.ro.testat.exercise.cpu.Datapath;
import de.ro.testat.fsm.FsmInstruction.Effect;

import java.util.ArrayList;
import java.util.List;

/**
 * Symbolic multicycle datapath with all lecture signals, for the FSM trainer. Same rules as
 * {@link Datapath}, but violations are reported instead of discarded.
 *
 * <p>Sources: [HH21, ch. 7]. See SOURCES.md.
 */
final class FsmDatapath {

    private FsmDatapath() {
    }

    /**
     * Registers and effect so far. rd/mem: last written value and number of writes; rfGeschrieben: the
     * register file was written (A, WriteData undefined afterwards); memFalsch: first wrong write or null.
     */
    record Snapshot(FsmValue pcReg, FsmValue aluOut, FsmValue data, FsmValue a, FsmValue wd,
                FsmValue rd, int rdSchreiben, FsmValue memAdr, FsmValue memWert, int memSchreiben, boolean rfGeschrieben,
                String memFalsch) {

        /** Key for the search (same situation = same result). */
        String key() {
            return pcReg.key + "|" + aluOut.key + "|" + data.key + "|" + a.key + "|" + wd.key + "|" + (rd == null ? "-" : rd.key)
                    + "|" + rdSchreiben + "|" + (memAdr == null ? "-" : memAdr.key + "<" + memWert.key) + "|" + memSchreiben
                    + "|" + rfGeschrieben + "|" + memFalsch;
        }
    }

    /**
     * One cycle: situation after it, ALUResult and Result, effects to display, rule violations and writes
     * that do not fit the instruction.
     */
    record Cycle(Snapshot nachher, FsmValue alu, FsmValue result, List<String> wirkungen, List<String> verstoesse,
                List<String> falsch) {

        boolean sauber() {
            return verstoesse.isEmpty() && falsch.isEmpty();
        }
    }

    /** After S0 (PC = PC + 4) and S1 (ALUOut = PC + imm, A = rs1, WriteData = rs2). */
    static Snapshot nachDecode(FsmInstruction b) {
        FsmValue pc = FsmValue.atom("pc");
        return new Snapshot(FsmValue.alu("add", pc, FsmValue.atom("4")),
                b.hatImm() ? FsmValue.alu("add", pc, FsmValue.atom("imm")) : FsmValue.UNBEKANNT, FsmValue.UNBEKANNT,
                register(b.hatRs1(), "rs1"), register(b.hatRs2(), "rs2"), null, 0, null, null, 0, false, null);
    }

    private static FsmValue register(boolean imFormat, String name) {
        return imFormat ? FsmValue.atom(name) : FsmValue.UNBEKANNT;
    }

    /** ALU operation for ALUOp: 00 add, 01 sub, 10 from funct3/funct7. */
    static String operation(FsmInstruction b, String aluOp) {
        if (aluOp == null) {
            return null;
        }
        return switch (aluOp) {
            case "00" -> "add";
            case "01" -> "sub";
            default -> b.funct();
        };
    }

    static FsmValue srcA(Snapshot l, String s) {
        return switch (s) {
            case "00" -> l.pcReg();
            case "01" -> FsmValue.atom("pc");
            default -> l.a();
        };
    }

    static FsmValue srcB(FsmInstruction b, Snapshot l, String s) {
        return switch (s) {
            case "00" -> l.wd();
            case "01" -> b.hatImm() ? FsmValue.atom("imm") : FsmValue.UNBEKANNT;
            default -> FsmValue.atom("4");
        };
    }

    static FsmValue aluWert(FsmInstruction b, Snapshot l, FsmSignals s) {
        if (s.srcA() == null || s.srcB() == null || s.aluOp() == null) {
            return FsmValue.UNBEKANNT;
        }
        return FsmValue.alu(operation(b, s.aluOp()), srcA(l, s.srcA()), srcB(b, l, s.srcB()));
    }

    static FsmValue resultWert(Snapshot l, FsmSignals s, FsmValue alu) {
        if (s.resultSrc() == null) {
            return FsmValue.UNBEKANNT;
        }
        return switch (s.resultSrc()) {
            case "00" -> l.aluOut();
            case "01" -> l.data();
            default -> alu;
        };
    }

    /** One cycle with signals s, starting from l. */
    static Cycle takt(FsmInstruction b, Snapshot l, FsmSignals s) {
        FsmValue alu = aluWert(b, l, s);
        FsmValue result = resultWert(l, s, alu);
        boolean adrAusAlu = "1".equals(s.adrSrc()) && "10".equals(s.resultSrc());
        FsmValue adr = s.adrSrc() == null ? FsmValue.UNBEKANNT : s.adrSrc().equals("0") ? l.pcReg() : adrAusAlu ? FsmValue.UNBEKANNT : result;

        List<String> verstoesse = regelVerstoesse(b, l, s, adrAusAlu);
        Snapshot neu = flanke(b, l, s, alu, result, adr);
        List<String> wirkungen = wirkungen(l, s, alu, result, adr);
        List<String> falsch = falscheWirkungen(b, l, s, result, adr, neu.pcReg(), verstoesse.isEmpty());
        return new Cycle(neu, alu, result, wirkungen, verstoesse, falsch);
    }

    /** Datapath rules, independent of what the instruction should do. */
    private static List<String> regelVerstoesse(FsmInstruction b, Snapshot l, FsmSignals s, boolean adrAusAlu) {
        List<String> v = new ArrayList<>();
        if (s.irWrite()) {
            v.add("IRWrite überschreibt das Befehlsregister (und OldPC) mit dem Wort an der Speicheradresse – "
                    + "IRWrite gehört nur in den Fetch-Zustand S0.");
        }
        if (s.regWrite() && "10".equals(s.resultSrc())) {
            v.add("RegWrite mit ResultSrc = 10: ALUResult darf im selben Takt nicht ins Registerfeld "
                    + "(nur in den PC, wie in Fetch). Dafür wird das Ergebnis erst in ALUOut gespeichert.");
        }
        if (s.regWrite() && !b.hatRd()) {
            v.add("RegWrite: Im " + b.typ() + "-Typ gibt es kein rd – die Bits 11:7 gehören zum Immediate, "
                    + "geschrieben würde ein beliebiges Register.");
        }
        if (s.memWrite() && adrAusAlu) {
            v.add("MemWrite mit AdrSrc = 1 und ResultSrc = 10: Die Adresse käme direkt aus der ALU im selben Takt. "
                    + "Die Adresse wird erst in ALUOut gespeichert.");
        } else if (s.memWrite() && "0".equals(s.adrSrc())) {
            v.add("MemWrite mit AdrSrc = 0: Geschrieben würde an die Adresse im PC-Register (" + l.pcReg().text
                    + ", der nächste Befehl).");
        }
        return v;
    }

    /** What goes into registers and memory at the clock edge. */
    private static Snapshot flanke(FsmInstruction b, Snapshot l, FsmSignals s, FsmValue alu, FsmValue result, FsmValue adr) {
        Effect z = b.ziel();
        FsmValue pcNeu = l.pcReg();
        if (s.pcUpdate()) {
            pcNeu = result;
        } else if (s.branch()) {
            pcNeu = FsmValue.wenn(alu, result, l.pcReg());
        }
        FsmValue rd = s.regWrite() ? result : l.rd();
        int rdSchreiben = l.rdSchreiben() + (s.regWrite() ? 1 : 0);
        FsmValue memAdr = l.memAdr(), memWert = l.memWert();
        int memSchreiben = l.memSchreiben();
        String memFalsch = l.memFalsch();
        if (s.memWrite()) {
            memAdr = adr;
            memWert = l.wd();
            memSchreiben++;
            if (memFalsch == null && (z.memAdr() == null || !adr.gleich(z.memAdr()) || !l.wd().gleich(z.memWert()))) {
                memFalsch = "Mem[" + adr.text + "] ← " + l.wd().text;
            }
        }
        boolean rf = l.rfGeschrieben() || s.regWrite();
        // Data takes the old memory content (also in the write cycle); after a write it is unknown whether
        // another symbolic address is the same, so the read value is undefined
        FsmValue data = l.memSchreiben() > 0 ? FsmValue.UNBEKANNT : FsmValue.mem(adr);
        return new Snapshot(pcNeu, alu, data, register(!rf && b.hatRs1(), "rs1"), register(!rf && b.hatRs2(), "rs2"),
                rd, rdSchreiben, memAdr, memWert, memSchreiben, rf, memFalsch);
    }

    /** Register transfers to display ("ALUOut ← rs1 + imm"). */
    private static List<String> wirkungen(Snapshot l, FsmSignals s, FsmValue alu, FsmValue result, FsmValue adr) {
        List<String> w = new ArrayList<>();
        if ("1".equals(s.adrSrc()) && !s.memWrite()) {
            w.add(l.memSchreiben() > 0 ? "Data ← unbestimmt (gelesen nach einem Schreibzugriff)"
                    : "Data ← " + FsmValue.mem(adr).text);
        }
        if (s.memWrite()) {
            w.add("Mem[" + adr.text + "] ← " + l.wd().text);
        }
        if (s.regWrite()) {
            w.add("rd ← " + result.text);
        }
        if (s.pcUpdate()) {
            w.add("PC ← " + result.text);
        } else if (s.branch()) {
            w.add(alu.bekannt() && result.bekannt() ? "falls " + FsmValue.bedingung(alu) + ": PC ← " + result.text
                    : "PC ← " + FsmValue.UNBEKANNT.text);
        }
        if (s.aluBenutzt()) {
            w.add("ALUOut ← " + alu.text);
        }
        if (s.irWrite()) {
            w.add("IR ← " + FsmValue.mem(adr).text);
        }
        if (w.isEmpty()) {
            w.add("keine Wirkung");
        }
        return w;
    }

    /** Writes that do not fit the effect of the instruction. */
    private static List<String> falscheWirkungen(FsmInstruction b, Snapshot l, FsmSignals s, FsmValue result, FsmValue adr,
                                                 FsmValue pcNeu, boolean regelnOk) {
        Effect z = b.ziel();
        List<String> f = new ArrayList<>();
        if (s.regWrite() && b.hatRd()) {
            if (z.rd() == null) {
                f.add("RegWrite: " + b.wer() + " schreibt kein Register.");
            } else if (!result.gleich(z.rd())) {
                f.add("rd erhält " + result.text + " statt " + z.rd().text + ".");
            }
        }
        if (s.memWrite() && regelnOk) {
            if (z.memAdr() == null) {
                f.add("MemWrite: " + b.wer() + " schreibt nicht in den Speicher.");
            } else if (!adr.gleich(z.memAdr()) || !l.wd().gleich(z.memWert())) {
                f.add("Mem[" + adr.text + "] ← " + l.wd().text + " statt Mem[" + z.memAdr().text + "] ← " + z.memWert().text + ".");
            }
        }
        if ((s.pcUpdate() || s.branch()) && !pcNeu.gleich(z.pcAmEnde())) {
            if (z.pc() == null) {
                f.add((s.pcUpdate() ? "PCUpdate" : "Branch") + ": " + b.wer() + " springt nicht, der PC muss PC + 4 bleiben "
                        + "(schon in Fetch gesetzt).");
            } else if (s.branch() && !z.bedingterSprung()) {
                f.add("Branch setzt den PC nur, wenn Zero = 1 – " + b.wer() + " springt aber immer (PCUpdate).");
            } else if (s.pcUpdate() && z.bedingterSprung()) {
                f.add("PCUpdate setzt den PC immer – " + b.wer() + " springt aber nur, " + FsmValue.bedingung(z.pc().args.get(0))
                        + " gilt (Branch).");
            } else {
                f.add("Der PC wird " + pcNeu.text + " statt " + z.pc().text + ".");
            }
        }
        return f;
    }

    /** Is the effect complete (and nothing wrong in memory)? */
    static boolean fertig(FsmInstruction b, Snapshot l) {
        Effect z = b.ziel();
        boolean rdOk = z.rd() == null ? l.rdSchreiben() == 0 : l.rdSchreiben() > 0 && z.rd().gleich(l.rd());
        boolean memOk = z.memAdr() == null ? l.memSchreiben() == 0
                : l.memSchreiben() > 0 && l.memFalsch() == null && z.memAdr().gleich(l.memAdr()) && z.memWert().gleich(l.memWert());
        return rdOk && memOk && l.pcReg().gleich(z.pcAmEnde());
    }
}
