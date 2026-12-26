package de.ro.testat.fsm;

import de.ro.testat.fsm.FsmDatapath.Cycle;
import de.ro.testat.fsm.FsmDatapath.Snapshot;
import de.ro.testat.fsm.FsmInstruction.Effect;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Feedback texts for the FSM trainer: hints for the wrong state (compared with the most similar fitting
 * state) and the consequences. Never shows the solution.
 *
 * <p>Sources: [KJH19]. See SOURCES.md.
 */
final class FsmFeedback {

    private FsmFeedback() {
    }

    /**
     * Hints for the state with signals s: rule violations, wrong effects, signals that differ from the most
     * similar fitting state, why registers are undefined.
     *
     * @param rest states after this one in which the effect must still be reachable
     */
    static List<String> hinweise(FsmInstruction b, FsmSearch suche, Snapshot vorher, FsmSignals s, Cycle t, int rest,
                                 boolean ersterZustand) {
        List<String> beste = null;
        FsmSignals besterKandidat = null;
        for (FsmSignals c : suche.passende(vorher, rest)) {
            List<String> d = unterschiede(b, vorher, s, c, t);
            if (beste == null || d.size() < beste.size()) {
                beste = d;
                besterKandidat = c;
            }
        }
        Set<String> h = new LinkedHashSet<>(t.verstoesse());
        if (h.isEmpty()) {
            h.addAll(t.falsch());
        }
        String ausAlu = "1".equals(s.adrSrc()) && "10".equals(s.resultSrc()) && !s.memWrite()
                ? "AdrSrc = 1 mit ResultSrc = 10: Die Speicheradresse käme direkt aus der ALU, zu spät für den Speicher im selben "
                + "Takt. Sie wird erst in ALUOut gespeichert." : null;
        if (ausAlu != null) {
            h.add(ausAlu);
        }
        List<String> offen = unbestimmt(b, vorher, s, ersterZustand);
        if (beste != null) {
            for (String d : beste) {
                // ResultSrc is already explained above or by the undefined register below
                boolean doppelt = d.startsWith("ResultSrc = ") && (h.stream().anyMatch(x -> x.contains("ResultSrc = "))
                        || offen.stream().anyMatch(x -> x.startsWith("ResultSrc = ")));
                if (!doppelt) {
                    h.add(d);
                }
            }
            h.addAll(aluHinweise(b, vorher, s, t, besterKandidat));
        }
        h.addAll(offen);
        return zuVielVerbinden(new ArrayList<>(h), s);
    }

    /** add with ALUOp = 00: correct, but the state is shared with sub, and, ... */
    static String festeOperation(FsmInstruction b, String aluOp) {
        return "ALUOp = " + aluOp + " passt hier aber nur für " + b.wen() + ": Der Automat sieht nur den Opcode, und den haben alle "
                + b.typ() + "-Typ-" + (b.typ() == 'I' ? "ALU-Befehle" : "Befehle") + " gemeinsam. In der Vorlesung wählt deshalb der "
                + "ALU-Decoder die Operation aus " + (b.typ() == 'I' ? "funct3" : "funct3/funct7") + ".";
    }

    private static final String ZU_VIEL = " ist hier zu viel";

    /**
     * A superfluous write signal and its wrong effect are one reason: "RegWrite ist hier zu viel: rd erhält ...".
     * If the effect already names the signal ("RegWrite: jm schreibt kein Register."), that sentence is enough.
     */
    private static List<String> zuVielVerbinden(List<String> h, FsmSignals s) {
        for (String signal : List.of("RegWrite", "MemWrite", "PCUpdate", "Branch")) {
            String zuViel = signal + ZU_VIEL + ".";
            if (!h.contains(zuViel)) {
                continue;
            }
            for (int i = 0; i < h.size(); i++) {
                String x = h.get(i);
                boolean nennt = !x.equals(zuViel) && x.startsWith(signal);
                boolean wirkung = switch (signal) {
                    case "RegWrite" -> x.startsWith("rd erhält");
                    case "MemWrite" -> x.startsWith("Mem[");
                    default -> x.startsWith("Der PC wird") && s.pcUpdate() == signal.equals("PCUpdate");
                };
                if (nennt || wirkung) {
                    if (wirkung) {
                        h.set(i, signal + ZU_VIEL + ": " + x);
                    }
                    h.remove(zuViel);
                    break;
                }
            }
        }
        return h;
    }

    /** What the ALU computes compared with what is needed (e.g. "In der Rechnung fehlt imm."). */
    private static List<String> aluHinweise(FsmInstruction b, Snapshot vorher, FsmSignals s, Cycle t, FsmSignals soll) {
        List<String> h = new ArrayList<>();
        FsmValue sollWert = FsmDatapath.aluWert(b, vorher, soll);
        if (!soll.aluBenutzt() || !s.aluBenutzt() || t.alu().gleich(sollWert)) {
            return h;
        }
        // known ALU inputs, even if a signal is missing or a register is undefined
        List<String> ist = new ArrayList<>();
        if (s.srcA() != null) {
            ist.addAll(FsmDatapath.srcA(vorher, s.srcA()).atome());
        }
        if (s.srcB() != null) {
            ist.addAll(FsmDatapath.srcB(b, vorher, s.srcB()).atome());
        }
        Set<String> fehlt = FsmValue.ohne(sollWert.atome(), ist);
        Set<String> zuviel = FsmValue.ohne(ist, sollWert.atome());
        if (!fehlt.isEmpty() || !zuviel.isEmpty()) {
            String satz = fehlt.isEmpty() ? "" : "In der Rechnung " + (fehlt.size() == 1 ? "fehlt " : "fehlen ") + namen(fehlt);
            if (!zuviel.isEmpty()) {
                satz += (satz.isEmpty() ? "" : "; ") + namen(zuviel) + (zuviel.size() == 1 ? " gehört" : " gehören")
                        + (fehlt.isEmpty() ? " nicht in die Rechnung" : " nicht hinein");
            }
            boolean nurVier = zuviel.contains("4") && !zuviel.contains("pc") && "00".equals(s.srcA());
            h.add(satz + "." + (nurVier ? " Das PC-Register enthält nach Fetch schon PC + 4, die Adresse des Befehls steht in OldPC." : ""));
        } else if (t.alu().bekannt() && s.aluOp().equals(soll.aluOp())) {
            h.add("Die ALU rechnet " + t.alu().text + ", das passt nicht.");
        }
        return h;
    }

    /** "rs1", "PC und 4": atoms as in the effect. */
    private static String namen(Set<String> atome) {
        List<String> n = new ArrayList<>();
        for (String a : atome) {
            n.add(a.equals("pc") ? "PC" : a);
        }
        return String.join(" und ", n);
    }

    /** Why a register used by the state is undefined. */
    private static List<String> unbestimmt(FsmInstruction b, Snapshot vorher, FsmSignals s, boolean ersterZustand) {
        List<String> h = new ArrayList<>();
        if ("00".equals(s.resultSrc()) && !vorher.aluOut().bekannt()) {
            h.add("ResultSrc = 00 wählt ALUOut. " + (ersterZustand
                    ? "Nach Decode steht dort PC + imm – im R-Typ gibt es kein Immediate, ALUOut ist also unbestimmt."
                    : "ALUOut übernimmt in jedem Takt das neue ALU-Ergebnis. Im Zustand davor rechnet die ALU nichts Bestimmtes, "
                    + "deshalb ist ALUOut hier unbestimmt."));
        }
        if ("01".equals(s.resultSrc()) && !vorher.data().bekannt()) {
            if (vorher.memSchreiben() > 0) {
                h.add("ResultSrc = 01 wählt Data. Data ist hier unbestimmt: Gelesen wurde nach einem Schreibzugriff – die Adressen könnten gleich sein. "
                        + "Erst lesen, dann schreiben.");
            } else {
                h.add("ResultSrc = 01 wählt Data. " + (ersterZustand ? "Data enthält nach Decode nichts Brauchbares – gelesen wird erst in einem Zustand mit AdrSrc = 1."
                        : "Data übernimmt in jedem Takt das Wort an der Speicheradresse. Im Zustand davor wird nichts Bestimmtes "
                        + "gelesen (AdrSrc = 1 fehlt oder die Adresse ist unbestimmt), deshalb ist Data hier unbestimmt."));
            }
        }
        if (vorher.rfGeschrieben() && (("10".equals(s.srcA()) && b.hatRs1()) || ("00".equals(s.srcB()) && b.hatRs2())
                || (s.memWrite() && b.hatRs2()))) {
            h.add("Nach RegWrite sind A und WriteData unbestimmt: rd kann dasselbe Register wie rs1 oder rs2 sein.");
        }
        return h;
    }

    /** Signals that differ from the fitting state c, with their meaning in this cycle. */
    private static List<String> unterschiede(FsmInstruction b, Snapshot l, FsmSignals s, FsmSignals c, Cycle t) {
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
            } : namen[i] + ZU_VIEL + ".");
        }
        return d;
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
    private static String bedeutung(FsmInstruction b, Snapshot l, String signal, String wert, Cycle t) {
        return switch (signal) {
            case "ALUSrcA" -> switch (wert) {
                case "00" -> "Eingang A der ALU ist das PC-Register (= " + l.pcReg().text + ")";
                case "01" -> "Eingang A der ALU ist OldPC (= PC, die Adresse des Befehls)";
                default -> b.hatRs1() ? "Eingang A der ALU ist Register A (= " + l.a().text + ")"
                        : "Eingang A der ALU ist Register A – im " + b.typ() + "-Typ gibt es kein rs1, die Bits 19:15 gehören zum "
                        + "Immediate, A ist also ein beliebiges Register";
            };
            case "ALUSrcB" -> switch (wert) {
                case "00" -> b.hatRs2() ? "Eingang B der ALU ist WriteData (= " + l.wd().text + ")"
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
                case "00" -> "Result ist ALUOut (= " + l.aluOut().text + ")";
                case "01" -> "Result ist Data (= " + l.data().text + ")";
                default -> "Result ist ALUResult (= " + t.alu().text + ")";
            };
            default -> wert.equals("0") ? "die Speicheradresse ist das PC-Register (= " + l.pcReg().text + ")"
                    : "die Speicheradresse ist Result (= " + t.result().text + ")";
        };
    }

    /** What differs from the effect of the instruction at the end. */
    static List<String> folge(FsmInstruction b, Snapshot l, boolean sauber) {
        Effect z = b.ziel();
        List<String> f = new ArrayList<>();
        if (z.rd() == null && l.rdSchreiben() > 0) {
            f.add("rd wird geschrieben (rd ← " + l.rd().text + "), obwohl " + b.wer() + " kein Register schreibt.");
        } else if (z.rd() != null && l.rdSchreiben() == 0) {
            f.add("rd wird nicht geschrieben (gewünscht: rd ← " + z.rd().text + ").");
        } else if (z.rd() != null && !z.rd().gleich(l.rd())) {
            f.add("rd erhält am Ende " + l.rd().text + " statt " + z.rd().text + ".");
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
        FsmValue pcSoll = z.pcAmEnde();
        if (!pcSoll.gleich(l.pcReg())) {
            f.add("Der PC ist am Ende " + l.pcReg().text + " statt " + pcSoll.text + ".");
        }
        if (f.isEmpty()) {
            f.add(sauber ? "Am Ende stimmt die Wirkung." : "Am Ende stimmt die Wirkung zwar, aber unterwegs passiert etwas, "
                    + "das der Befehl nicht darf (siehe oben).");
        }
        return f;
    }
}
