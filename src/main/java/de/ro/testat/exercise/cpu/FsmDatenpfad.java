package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.cpu.FsmBefehl.Ziel;

import java.util.ArrayList;
import java.util.List;

/**
 * Symbolic multicycle datapath with all lecture signals, for the FSM trainer. Same rules as
 * {@link Datapath}, but violations are reported instead of discarded.
 *
 * <p>Sources: [HH21, ch. 7]. See QUELLEN.md.
 */
final class FsmDatenpfad {

    private FsmDatenpfad() {
    }

    /**
     * Registers and effect so far. rd/mem: last written value and number of writes; rfGeschrieben: the
     * register file was written (A, WriteData undefined afterwards); memFalsch: first wrong write or null.
     */
    record Lage(FsmWert pcReg, FsmWert aluOut, FsmWert data, FsmWert a, FsmWert wd,
                FsmWert rd, int rdSchreiben, FsmWert memAdr, FsmWert memWert, int memSchreiben, boolean rfGeschrieben,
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
    record Takt(Lage nachher, FsmWert alu, FsmWert result, List<String> wirkungen, List<String> verstoesse,
                List<String> falsch) {

        boolean sauber() {
            return verstoesse.isEmpty() && falsch.isEmpty();
        }
    }

    /** After S0 (PC = PC + 4) and S1 (ALUOut = PC + imm, A = rs1, WriteData = rs2). */
    static Lage nachDecode(FsmBefehl b) {
        FsmWert pc = FsmWert.atom("pc");
        return new Lage(FsmWert.alu("add", pc, FsmWert.atom("4")),
                b.hatImm() ? FsmWert.alu("add", pc, FsmWert.atom("imm")) : FsmWert.UNBEKANNT, FsmWert.UNBEKANNT,
                register(b.hatRs1(), "rs1"), register(b.hatRs2(), "rs2"), null, 0, null, null, 0, false, null);
    }

    private static FsmWert register(boolean imFormat, String name) {
        return imFormat ? FsmWert.atom(name) : FsmWert.UNBEKANNT;
    }

    /** ALU operation for ALUOp: 00 add, 01 sub, 10 from funct3/funct7. */
    static String operation(FsmBefehl b, String aluOp) {
        if (aluOp == null) {
            return null;
        }
        return switch (aluOp) {
            case "00" -> "add";
            case "01" -> "sub";
            default -> b.funct();
        };
    }

    static FsmWert srcA(Lage l, String s) {
        return switch (s) {
            case "00" -> l.pcReg();
            case "01" -> FsmWert.atom("pc");
            default -> l.a();
        };
    }

    static FsmWert srcB(FsmBefehl b, Lage l, String s) {
        return switch (s) {
            case "00" -> l.wd();
            case "01" -> b.hatImm() ? FsmWert.atom("imm") : FsmWert.UNBEKANNT;
            default -> FsmWert.atom("4");
        };
    }

    static FsmWert aluWert(FsmBefehl b, Lage l, FsmSignale s) {
        if (s.srcA() == null || s.srcB() == null || s.aluOp() == null) {
            return FsmWert.UNBEKANNT;
        }
        return FsmWert.alu(operation(b, s.aluOp()), srcA(l, s.srcA()), srcB(b, l, s.srcB()));
    }

    static FsmWert resultWert(Lage l, FsmSignale s, FsmWert alu) {
        if (s.resultSrc() == null) {
            return FsmWert.UNBEKANNT;
        }
        return switch (s.resultSrc()) {
            case "00" -> l.aluOut();
            case "01" -> l.data();
            default -> alu;
        };
    }

    /** One cycle with signals s, starting from l. */
    static Takt takt(FsmBefehl b, Lage l, FsmSignale s) {
        FsmWert alu = aluWert(b, l, s);
        FsmWert result = resultWert(l, s, alu);
        boolean adrAusAlu = "1".equals(s.adrSrc()) && "10".equals(s.resultSrc());
        FsmWert adr = s.adrSrc() == null ? FsmWert.UNBEKANNT : s.adrSrc().equals("0") ? l.pcReg() : adrAusAlu ? FsmWert.UNBEKANNT : result;

        List<String> verstoesse = regelVerstoesse(b, l, s, adrAusAlu);
        Lage neu = flanke(b, l, s, alu, result, adr);
        List<String> wirkungen = wirkungen(l, s, alu, result, adr, adrAusAlu);
        List<String> falsch = falscheWirkungen(b, l, s, result, adr, neu.pcReg(), verstoesse.isEmpty());
        return new Takt(neu, alu, result, wirkungen, verstoesse, falsch);
    }

    /** Datapath rules, independent of what the instruction should do. */
    private static List<String> regelVerstoesse(FsmBefehl b, Lage l, FsmSignale s, boolean adrAusAlu) {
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
    private static Lage flanke(FsmBefehl b, Lage l, FsmSignale s, FsmWert alu, FsmWert result, FsmWert adr) {
        Ziel z = b.ziel();
        FsmWert pcNeu = l.pcReg();
        if (s.pcUpdate()) {
            pcNeu = result;
        } else if (s.branch()) {
            pcNeu = FsmWert.wenn(alu, result, l.pcReg());
        }
        FsmWert rd = s.regWrite() ? result : l.rd();
        int rdSchreiben = l.rdSchreiben() + (s.regWrite() ? 1 : 0);
        FsmWert memAdr = l.memAdr(), memWert = l.memWert();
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
        FsmWert data = l.memSchreiben() > 0 ? FsmWert.UNBEKANNT : FsmWert.mem(adr);
        return new Lage(pcNeu, alu, data, register(!rf && b.hatRs1(), "rs1"), register(!rf && b.hatRs2(), "rs2"),
                rd, rdSchreiben, memAdr, memWert, memSchreiben, rf, memFalsch);
    }

    /** Register transfers to display ("ALUOut ← rs1 + imm"). */
    private static List<String> wirkungen(Lage l, FsmSignale s, FsmWert alu, FsmWert result, FsmWert adr, boolean adrAusAlu) {
        List<String> w = new ArrayList<>();
        if ("1".equals(s.adrSrc()) && !s.memWrite()) {
            w.add(adrAusAlu ? "Data ← ? (Adresse käme direkt aus der ALU – zu spät für den Speicher)"
                    : l.memSchreiben() > 0 ? "Data ← ? (nach dem Schreibzugriff unbestimmt)" : "Data ← " + FsmWert.mem(adr).text);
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
            w.add(alu.bekannt() && result.bekannt() ? "falls " + FsmWert.bedingung(alu) + ": PC ← " + result.text
                    : "PC ← ? (Branch, aber " + (alu.bekannt() ? "Result" : "die ALU") + " ist unbestimmt)");
        }
        if (s.aluBenutzt()) {
            w.add("ALUOut ← " + alu.text);
        }
        if (s.irWrite()) {
            w.add("IR ← " + FsmWert.mem(adr).text);
        }
        if (w.isEmpty()) {
            w.add("keine Wirkung");
        }
        return w;
    }

    /** Writes that do not fit the effect of the instruction. */
    private static List<String> falscheWirkungen(FsmBefehl b, Lage l, FsmSignale s, FsmWert result, FsmWert adr,
                                                 FsmWert pcNeu, boolean regelnOk) {
        Ziel z = b.ziel();
        List<String> f = new ArrayList<>();
        if (s.regWrite() && b.hatRd()) {
            if (z.rd() == null) {
                f.add("RegWrite: " + b.wer() + " schreibt kein Register, hier passiert aber rd ← " + result.text + ".");
            } else if (!result.gleich(z.rd())) {
                f.add("rd erhält " + result.satz() + " statt " + z.rd().text + ".");
            }
        }
        if (s.memWrite() && regelnOk) {
            if (z.memAdr() == null) {
                f.add("MemWrite: " + b.wer() + " schreibt nicht in den Speicher, hier passiert aber Mem[" + adr.text + "] ← "
                        + l.wd().text + ".");
            } else if (!adr.gleich(z.memAdr()) || !l.wd().gleich(z.memWert())) {
                f.add("Mem[" + adr.text + "] ← " + l.wd().text + " statt Mem[" + z.memAdr().text + "] ← " + z.memWert().text + ".");
            }
        }
        if ((s.pcUpdate() || s.branch()) && !pcNeu.gleich(z.pcAmEnde())) {
            if (z.pc() == null) {
                f.add((s.pcUpdate() ? "PCUpdate" : "Branch") + ": " + b.wer() + " springt nicht, der PC muss PC + 4 bleiben "
                        + "(schon in Fetch gesetzt). Hier wird er " + pcNeu.satz() + ".");
            } else if (s.branch() && !z.bedingterSprung()) {
                f.add("Branch setzt den PC nur, wenn Zero = 1 – " + b.wer() + " springt aber immer (PCUpdate).");
            } else if (s.pcUpdate() && z.bedingterSprung()) {
                f.add("PCUpdate setzt den PC immer – " + b.wer() + " springt aber nur, " + FsmWert.bedingung(z.pc().args.get(0))
                        + " gilt (Branch).");
            } else {
                f.add("Der PC wird " + pcNeu.satz() + " statt " + z.pc().text + ".");
            }
        }
        return f;
    }

    /** Is the effect complete (and nothing wrong in memory)? */
    static boolean fertig(FsmBefehl b, Lage l) {
        Ziel z = b.ziel();
        boolean rdOk = z.rd() == null ? l.rdSchreiben() == 0 : l.rdSchreiben() > 0 && z.rd().gleich(l.rd());
        boolean memOk = z.memAdr() == null ? l.memSchreiben() == 0
                : l.memSchreiben() > 0 && l.memFalsch() == null && z.memAdr().gleich(l.memAdr()) && z.memWert().gleich(l.memWert());
        return rdOk && memOk && l.pcReg().gleich(z.pcAmEnde());
    }
}
