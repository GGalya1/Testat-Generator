package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.cpu.FsmBefehl.Ziel;
import de.ro.testat.exercise.cpu.FsmDatenpfad.Lage;
import de.ro.testat.exercise.cpu.FsmDatenpfad.Takt;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Feedback texts for the FSM trainer: hints for the wrong state (compared with the most similar fitting
 * state) and the consequences. Never shows the solution.
 *
 * <p>Sources: [KJH19]. See QUELLEN.md.
 */
final class FsmRueckmeldung {

    private FsmRueckmeldung() {
    }

    /**
     * Hints for the state with signals s: rule violations, wrong effects, signals that differ from the most
     * similar fitting state, why registers are undefined.
     *
     * @param rest states after this one in which the effect must still be reachable
     */
    static List<String> hinweise(FsmBefehl b, FsmSuche suche, Lage vorher, FsmSignale s, Takt t, int rest,
                                 boolean ersterZustand) {
        List<String> beste = null;
        FsmSignale besterKandidat = null;
        for (FsmSignale c : suche.passende(vorher, rest)) {
            List<String> d = unterschiede(b, vorher, s, c, t);
            if (beste == null || d.size() < beste.size()) {
                beste = d;
                besterKandidat = c;
            }
        }
        Set<String> h = new LinkedHashSet<>(t.verstoesse());
        h.addAll(t.falsch());
        if (beste != null) {
            h.addAll(beste);
            h.addAll(aluHinweise(b, vorher, s, t, besterKandidat));
        }
        h.addAll(unbestimmt(b, vorher, s, ersterZustand));
        if ("1".equals(s.adrSrc()) && "10".equals(s.resultSrc())) {
            h.add("Mit AdrSrc = 1 und ResultSrc = 10 käme die Speicheradresse direkt aus der ALU – zu spät für den Speicher "
                    + "im selben Takt. Im Mehrtakt-Prozessor wird die Adresse erst in ALUOut gespeichert.");
        }
        return new ArrayList<>(h);
    }

    /** What the ALU computes compared with what is needed (e.g. "imm wird nicht verwendet"). */
    private static List<String> aluHinweise(FsmBefehl b, Lage vorher, FsmSignale s, Takt t, FsmSignale soll) {
        List<String> h = new ArrayList<>();
        FsmWert sollWert = FsmDatenpfad.aluWert(b, vorher, soll);
        if (!soll.aluBenutzt() || !s.aluBenutzt() || t.alu().gleich(sollWert)) {
            return h;
        }
        // known ALU inputs, even if a signal is missing or a register is undefined
        List<String> ist = new ArrayList<>();
        if (s.srcA() != null) {
            ist.addAll(FsmDatenpfad.srcA(vorher, s.srcA()).atome());
        }
        if (s.srcB() != null) {
            ist.addAll(FsmDatenpfad.srcB(b, vorher, s.srcB()).atome());
        }
        Set<String> fehlt = FsmWert.ohne(sollWert.atome(), ist);
        Set<String> zuviel = FsmWert.ohne(ist, sollWert.atome());
        for (String a : fehlt) {
            h.add(switch (a) {
                case "imm" -> "Das Immediate (imm) aus dem Befehl wird nicht verwendet.";
                case "pc" -> "Die Adresse des Befehls (PC) wird nicht verwendet.";
                case "4" -> "Die Konstante 4 wird nicht verwendet.";
                default -> a + " wird nicht verwendet.";
            });
        }
        for (String a : zuviel) {
            h.add(switch (a) {
                case "4" -> "Die 4 gehört hier nicht dazu" + ("00".equals(s.srcA())
                        ? " (das PC-Register enthält nach Fetch schon PC + 4, die Adresse des Befehls steht in OldPC)." : ".");
                case "pc" -> "Der PC gehört hier nicht dazu.";
                default -> a + " gehört hier nicht dazu.";
            });
        }
        if (fehlt.isEmpty() && zuviel.isEmpty() && t.alu().bekannt()) {
            h.add("Die ALU rechnet " + t.alu().text + " – die Operation passt nicht.");
        }
        return h;
    }

    /** Why a register used by the state is undefined. */
    private static List<String> unbestimmt(FsmBefehl b, Lage vorher, FsmSignale s, boolean ersterZustand) {
        List<String> h = new ArrayList<>();
        if ("00".equals(s.resultSrc()) && !vorher.aluOut().bekannt()) {
            h.add(ersterZustand ? "Nach Decode steht in ALUOut PC + imm – im R-Typ gibt es kein Immediate, ALUOut ist also unbestimmt."
                    : "ALUOut übernimmt in jedem Takt das neue ALU-Ergebnis. Im Zustand davor rechnet die ALU nichts Bestimmtes, "
                    + "deshalb ist ALUOut hier unbestimmt.");
        }
        if ("01".equals(s.resultSrc()) && !vorher.data().bekannt()) {
            if (vorher.memSchreiben() > 0) {
                h.add("Data ist hier unbestimmt: Gelesen wurde nach einem Schreibzugriff – die Adressen könnten gleich sein. "
                        + "Erst lesen, dann schreiben.");
            } else {
                h.add(ersterZustand ? "Data enthält nach Decode nichts Brauchbares – gelesen wird erst in einem Zustand mit AdrSrc = 1."
                        : "Data übernimmt in jedem Takt das Wort an der Speicheradresse. Im Zustand davor wird nichts Bestimmtes "
                        + "gelesen (AdrSrc = 1 fehlt oder die Adresse ist unbestimmt), deshalb ist Data hier unbestimmt.");
            }
        }
        if (vorher.rfGeschrieben() && (("10".equals(s.srcA()) && b.hatRs1()) || ("00".equals(s.srcB()) && b.hatRs2())
                || (s.memWrite() && b.hatRs2()))) {
            h.add("Nach RegWrite sind A und WriteData unbestimmt: rd kann dasselbe Register wie rs1 oder rs2 sein.");
        }
        return h;
    }

    /** Signals that differ from the fitting state c, with their meaning in this cycle. */
    private static List<String> unterschiede(FsmBefehl b, Lage l, FsmSignale s, FsmSignale c, Takt t) {
        List<String> d = new ArrayList<>();
        String[][] mux = {
                {"ALUSrcA", s.srcA(), c.srcA()}, {"ALUSrcB", s.srcB(), c.srcB()}, {"ALUOp", s.aluOp(), c.aluOp()},
                {"ResultSrc", s.resultSrc(), c.resultSrc()}, {"AdrSrc", s.adrSrc(), c.adrSrc()}};
        for (String[] m : mux) {
            if (m[2] == null || m[2].equals(m[1])) {
                continue; // don't care or equal in the fitting state
            }
            d.add(m[1] == null ? m[0] + " fehlt: " + fehltText(m[0])
                    : m[0] + " = " + m[1] + ": " + bedeutung(b, l, m[0], m[1], t) + ".");
        }
        String[] namen = {"RegWrite", "MemWrite", "PCUpdate", "Branch"};
        boolean[] ist = {s.regWrite(), s.memWrite(), s.pcUpdate(), s.branch()};
        boolean[] soll = {c.regWrite(), c.memWrite(), c.pcUpdate(), c.branch()};
        for (int i = 0; i < namen.length; i++) {
            if (ist[i] == soll[i]) {
                continue;
            }
            d.add(soll[i] ? namen[i] + " fehlt: " + switch (namen[i]) {
                case "RegWrite" -> "In diesem Zustand wird nichts ins Registerfeld geschrieben.";
                case "MemWrite" -> "Der Speicher wird nicht beschrieben.";
                case "PCUpdate" -> "Der PC übernimmt Result nicht.";
                default -> "Der PC wird nie auf das Sprungziel gesetzt.";
            } : namen[i] + " ist hier zu viel (" + zuviel(namen[i], t) + ").");
        }
        return d;
    }

    /** Effect of a superfluous write signal ("rd ← ..."). */
    private static String zuviel(String signal, Takt t) {
        for (String w : t.wirkungen()) {
            if ((signal.equals("RegWrite") && w.startsWith("rd ←")) || (signal.equals("MemWrite") && w.startsWith("Mem["))
                    || ((signal.equals("PCUpdate") || signal.equals("Branch")) && (w.startsWith("PC ←") || w.startsWith("falls")))) {
                return w;
            }
        }
        return "schreibt etwas, das der Befehl nicht braucht";
    }

    private static String fehltText(String signal) {
        return switch (signal) {
            case "ALUSrcA" -> "Eingang A der ALU ist unbestimmt.";
            case "ALUSrcB" -> "Eingang B der ALU ist unbestimmt.";
            case "ALUOp" -> "Die ALU-Operation ist unbestimmt.";
            case "ResultSrc" -> "Result ist unbestimmt.";
            default -> "Die Speicheradresse ist unbestimmt.";
        };
    }

    /** What a multiplexer value selects in this cycle, with its value. */
    private static String bedeutung(FsmBefehl b, Lage l, String signal, String wert, Takt t) {
        return switch (signal) {
            case "ALUSrcA" -> switch (wert) {
                case "00" -> "Eingang A der ALU ist das PC-Register (= " + l.pcReg().text + ")";
                case "01" -> "Eingang A der ALU ist OldPC (= PC, die Adresse des Befehls)";
                default -> b.hatRs1() ? "Eingang A der ALU ist Register A (= " + l.a().satz() + ")"
                        : "Eingang A der ALU ist Register A – im " + b.typ() + "-Typ gibt es kein rs1, die Bits 19:15 gehören zum "
                        + "Immediate, A ist also ein beliebiges Register";
            };
            case "ALUSrcB" -> switch (wert) {
                case "00" -> b.hatRs2() ? "Eingang B der ALU ist WriteData (= " + l.wd().satz() + ")"
                        : "Eingang B der ALU ist WriteData – im " + b.typ() + "-Typ gibt es kein rs2, die Bits 24:20 gehören "
                        + "zum Immediate, WriteData ist also ein beliebiges Register";
                case "01" -> b.hatImm() ? "Eingang B der ALU ist ImmExt (= imm)" : "Eingang B ist ImmExt – im R-Typ gibt es kein Immediate";
                default -> "Eingang B der ALU ist die Konstante 4";
            };
            case "ALUOp" -> switch (wert) {
                case "00" -> "die ALU addiert";
                case "01" -> "die ALU subtrahiert";
                default -> b.funct() == null ? "die Operation kommt aus funct3/funct7 – für " + b.wen() + " ist sie nicht festgelegt"
                        : "die Operation kommt aus funct3/funct7 (für " + b.wen() + ": " + b.funct().toUpperCase(Locale.ROOT) + ")";
            };
            case "ResultSrc" -> switch (wert) {
                case "00" -> "Result ist ALUOut (= " + l.aluOut().satz() + ")";
                case "01" -> "Result ist Data (= " + l.data().satz() + ")";
                default -> "Result ist ALUResult (= " + t.alu().satz() + ")";
            };
            default -> wert.equals("0") ? "die Speicheradresse ist das PC-Register (= " + l.pcReg().text + ")"
                    : "die Speicheradresse ist Result (= " + t.result().satz() + ")";
        };
    }

    /** What differs from the effect of the instruction at the end. */
    static List<String> folge(FsmBefehl b, Lage l, boolean sauber) {
        Ziel z = b.ziel();
        List<String> f = new ArrayList<>();
        if (z.rd() == null && l.rdSchreiben() > 0) {
            f.add("rd wird geschrieben (rd ← " + l.rd().text + "), obwohl " + b.wer() + " kein Register schreibt.");
        } else if (z.rd() != null && l.rdSchreiben() == 0) {
            f.add("rd wird nicht geschrieben (gewünscht: rd ← " + z.rd().text + ").");
        } else if (z.rd() != null && !z.rd().gleich(l.rd())) {
            f.add("rd erhält am Ende " + l.rd().satz() + " statt " + z.rd().text + ".");
        }
        String soll = z.memAdr() == null ? null : "Mem[" + z.memAdr().text + "] ← " + z.memWert().text;
        if (z.memAdr() != null && l.memFalsch() != null && z.memAdr().gleich(l.memAdr()) && z.memWert().gleich(l.memWert())) {
            f.add("Der Speicher wird zusätzlich an einer falschen Stelle beschrieben (" + l.memFalsch() + ").");
        } else if (z.memAdr() == null && l.memSchreiben() > 0) {
            f.add("Der Speicher wird beschrieben (Mem[" + l.memAdr().text + "] ← " + l.memWert().text + "), obwohl " + b.wer()
                    + " nicht in den Speicher schreibt.");
        } else if (z.memAdr() != null && l.memSchreiben() == 0) {
            f.add("Der Speicher wird nicht beschrieben (gewünscht: " + soll + ").");
        } else if (z.memAdr() != null && (!z.memAdr().gleich(l.memAdr()) || !z.memWert().gleich(l.memWert()))) {
            f.add("Im Speicher passiert Mem[" + l.memAdr().text + "] ← " + l.memWert().text + " statt " + soll + ".");
        }
        FsmWert pcSoll = z.pcAmEnde();
        if (!pcSoll.gleich(l.pcReg())) {
            f.add("Der PC ist am Ende " + l.pcReg().satz() + " statt " + pcSoll.text + ".");
        }
        if (f.isEmpty()) {
            f.add(sauber ? "Am Ende stimmt die Wirkung." : "Am Ende stimmt die Wirkung zwar, aber unterwegs passiert etwas, "
                    + "das der Befehl nicht darf (siehe oben).");
        }
        return f;
    }
}
