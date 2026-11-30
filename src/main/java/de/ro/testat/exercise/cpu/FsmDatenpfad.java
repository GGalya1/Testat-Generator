package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.cpu.FsmBefehl.Ziel;

import java.util.ArrayList;
import java.util.List;

/**
 * Symbolisches Modell des Mehrtakt-Datenpfads (Harris &amp; Harris, RISC-V Edition) mit allen Signalen der
 * Vorlesung, fuer den Automaten-Trainer. Werte sind {@link FsmWert}e.
 *
 * <p>Regeln wie in {@link Datapath}: Die Register ALUOut, Data, A und WriteData uebernehmen in jedem Takt einen
 * neuen Wert; ALUResult darf im selben Takt nur in den PC, nicht ins Registerfeld und nicht als Speicheradresse.
 * Anders als {@link Datapath} werden Verstoesse nicht verworfen, sondern gemeldet. Befehlsformate zaehlen mit:
 * im I-Typ ist WriteData ein beliebiges Register, im S- und B-Typ gibt es kein rd.
 */
final class FsmDatenpfad {

    private FsmDatenpfad() {
    }

    /**
     * Register und bisherige Wirkung. rd/mem: zuletzt geschriebener Wert und Zahl der Schreibzugriffe;
     * rfGeschrieben: das Registerfeld wurde schon beschrieben (A, WriteData danach unbestimmt);
     * memFalsch: erster Schreibzugriff an eine falsche Stelle (Text) oder null.
     */
    record Lage(FsmWert pcReg, FsmWert aluOut, FsmWert data, FsmWert a, FsmWert wd,
                FsmWert rd, int rdSchreiben, FsmWert memAdr, FsmWert memWert, int memSchreiben, boolean rfGeschrieben,
                String memFalsch) {

        /** Schluessel fuer die Suche (gleiche Lage = gleiches Ergebnis). */
        String key() {
            return pcReg.key + "|" + aluOut.key + "|" + data.key + "|" + a.key + "|" + wd.key + "|" + (rd == null ? "-" : rd.key)
                    + "|" + rdSchreiben + "|" + (memAdr == null ? "-" : memAdr.key + "<" + memWert.key) + "|" + memSchreiben
                    + "|" + rfGeschrieben + "|" + memFalsch;
        }
    }

    /**
     * Ein Takt: Lage danach, Werte von ALUResult und Result, Wirkungen zum Anzeigen, Regelverstoesse und
     * Schreibzugriffe, die nicht zum Befehl passen.
     */
    record Takt(Lage nachher, FsmWert alu, FsmWert result, List<String> wirkungen, List<String> verstoesse,
                List<String> falsch) {

        boolean sauber() {
            return verstoesse.isEmpty() && falsch.isEmpty();
        }
    }

    /** Nach S0 (PC = PC + 4) und S1 (ALUOut = PC + imm, A = rs1, WriteData = rs2). */
    static Lage nachDecode(FsmBefehl b) {
        FsmWert pc = FsmWert.atom("pc");
        return new Lage(FsmWert.alu("add", pc, FsmWert.atom("4")),
                b.hatImm() ? FsmWert.alu("add", pc, FsmWert.atom("imm")) : FsmWert.UNBEKANNT, FsmWert.UNBEKANNT,
                register(b.hatRs1(), "rs1"), register(b.hatRs2(), "rs2"), null, 0, null, null, 0, false, null);
    }

    private static FsmWert register(boolean imFormat, String name) {
        return imFormat ? FsmWert.atom(name) : FsmWert.UNBEKANNT;
    }

    /** ALU-Operation fuer ALUOp: 00 addiert, 01 subtrahiert, 10 nach funct3/funct7 des Befehls. */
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

    /** Ein Takt mit den Signalen s, ausgehend von l. */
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

    /** Regeln des Datenpfads, unabhaengig davon, was der Befehl tun soll. */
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

    /** Was an der Taktflanke in die Register und den Speicher kommt. */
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
        // Data uebernimmt den alten Speicherinhalt (auch im Schreibtakt); nach einem Schreibzugriff ist unbekannt,
        // ob eine andere symbolische Adresse dieselbe ist - dann ist der gelesene Wert unbestimmt
        FsmWert data = l.memSchreiben() > 0 ? FsmWert.UNBEKANNT : FsmWert.mem(adr);
        return new Lage(pcNeu, alu, data, register(!rf && b.hatRs1(), "rs1"), register(!rf && b.hatRs2(), "rs2"),
                rd, rdSchreiben, memAdr, memWert, memSchreiben, rf, memFalsch);
    }

    /** Registertransfers zum Anzeigen ("ALUOut ← rs1 + imm"). */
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

    /** Schreibzugriffe, die nicht zur Wirkung des Befehls passen. */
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

    /** Ist die Wirkung des Befehls vollstaendig da (und nichts Falsches im Speicher)? */
    static boolean fertig(FsmBefehl b, Lage l) {
        Ziel z = b.ziel();
        boolean rdOk = z.rd() == null ? l.rdSchreiben() == 0 : l.rdSchreiben() > 0 && z.rd().gleich(l.rd());
        boolean memOk = z.memAdr() == null ? l.memSchreiben() == 0
                : l.memSchreiben() > 0 && l.memFalsch() == null && z.memAdr().gleich(l.memAdr()) && z.memWert().gleich(l.memWert());
        return rdOk && memOk && l.pcReg().gleich(z.pcAmEnde());
    }
}
