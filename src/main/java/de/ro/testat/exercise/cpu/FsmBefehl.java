package de.ro.testat.exercise.cpu;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Befehl fuer den Automaten-Trainer ({@link FsmTrainer}): Format und Wirkung.
 *
 * @param id        Kennung, z. B. "lw", "jalm" oder "eigen:rd,pc,mem"
 * @param typ       Format: R, I, S, B, U oder J (welche Felder es gibt)
 * @param funct     ALU-Operation bei ALUOp = 10 (aus funct3/funct7), null = nicht festgelegt
 * @param zustaende kleinste Zahl von Zustaenden nach Decode
 */
public record FsmBefehl(String id, Gruppe gruppe, String syntax, String format, char typ, String funct, Ziel ziel,
                        int zustaende) {

    /** Woher der Befehl kommt; die Kennung steht so im JSON fuer die Webseite. */
    public enum Gruppe {
        /** Steuerwerk der Vorlesung (S0-S10). */
        STANDARD("standard"),
        /** Katalog von mehrtakt-neu ({@link NewInstructionFsm#CATALOG}). */
        NEU("neu"),
        /** Aus Bausteinen zusammengestellt ({@link FsmKatalog#eigenerBefehl}). */
        EIGEN("eigen");

        private final String kennung;

        Gruppe(String kennung) {
            this.kennung = kennung;
        }

        public String kennung() {
            return kennung;
        }
    }

    /** Wirkung: rd, PC (null = bleibt PC + 4 aus Fetch), Speicher (Adresse, Wert; null = kein Schreibzugriff). */
    public record Ziel(FsmWert rd, FsmWert pc, FsmWert memAdr, FsmWert memWert) {

        /** PC am Ende: das Sprungziel, sonst PC + 4 aus Fetch. */
        FsmWert pcAmEnde() {
            return pc != null ? pc : FsmWert.alu("add", FsmWert.atom("pc"), FsmWert.atom("4"));
        }

        boolean bedingterSprung() {
            return pc != null && "wenn".equals(pc.op);
        }

        /** Alle Teilwerte der Wirkung (key): nur solche Werte lohnt es, in der ALU zu berechnen oder zu lesen. */
        Set<String> teile() {
            Set<String> s = new LinkedHashSet<>();
            for (FsmWert w : new FsmWert[]{rd, pc, memAdr, memWert}) {
                if (w != null) {
                    w.teile(s);
                }
            }
            return s;
        }
    }

    /** Derselbe Befehl mit der kleinsten Zahl von Zustaenden. */
    FsmBefehl mitZustaenden(int n) {
        return new FsmBefehl(id, gruppe, syntax, format, typ, funct, ziel, n);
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

    // Name im Satz: "lw" bzw. fuer eigene Befehle "der Befehl" (wer?), "diesen Befehl" (fuer wen?), "diesem Befehl" (von wem?)

    String wer() {
        return gruppe == Gruppe.EIGEN ? "der Befehl" : id;
    }

    String wen() {
        return gruppe == Gruppe.EIGEN ? "diesen Befehl" : id;
    }

    String wem() {
        return gruppe == Gruppe.EIGEN ? "diesem Befehl" : id;
    }

    /** Wirkung als Text, z. B. "rd ← Mem[rs1 + imm]; PC ← PC + 4 (schon in Fetch)". */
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
            List<FsmWert> a = ziel.pc().args;
            w.add("falls " + FsmWert.bedingung(a.get(0)) + ": PC ← " + a.get(1).text + ", sonst PC ← " + a.get(2).text);
        } else {
            w.add("PC ← " + ziel.pc().text);
        }
        return String.join("; ", w);
    }
}
