package de.ro.testat.probelauf;

import de.ro.testat.probelauf.RiscvParser.Befehl;
import de.ro.testat.probelauf.RiscvParser.Programm;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks the calling convention during a run (--streng) and reports each violation once with its line.
 * Registers are not changed.
 *
 * <p>Sources: [RV-psABI], [Lindig05]. See QUELLEN.md.
 */
final class Aufrufkonvention {

    /** Must be preserved by a function: sp, s0-s11. */
    private static final int[] ERHALTEN = {2, 8, 9, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27};
    /** t0-t6: undefined on entry to a function. */
    private static final int[] TEMPORAER = {5, 6, 7, 28, 29, 30, 31};

    /** Open call: return address, line, function name, sp/s0-s11 at the call. */
    private record Aufruf(int rueck, int zeile, String name, int[] werte) {
    }

    private final Programm p;
    /** Machine registers (same array, read only). */
    private final int[] x;
    private final List<Meldung> meldungen;

    private final ArrayDeque<Aufruf> offen = new ArrayDeque<>();
    private int aufrufe;
    private int verstoesse;
    /** Per register: why its value must not be used now (null = fine). */
    private final String[] ungueltig = new String[32];
    /** Violations already reported (line + kind), so a loop does not repeat them. */
    private final Set<String> gemeldet = new HashSet<>();

    Aufrufkonvention(Programm p, int[] x, List<Meldung> meldungen) {
        this.p = p;
        this.x = x;
        this.meldungen = meldungen;
    }

    int aufrufe() {
        return aufrufe;
    }

    int verstoesse() {
        return verstoesse;
    }

    /** The register was set: its value is valid again. */
    void geschrieben(int rd) {
        ungueltig[rd] = null;
    }

    /** Before execution: does the instruction read a register that is invalid by the convention? */
    void vorDemBefehl(Befehl i) {
        switch (i.op()) {
            case LUI, AUIPC, JAL, LI, LA -> {
            }
            case ECALL -> lese(i, 17);
            case ADDI, ANDI, ORI, XORI, SLTI, SLTIU, SLLI, SRLI, SRAI, LB, LH, LW, LBU, LHU, JALR -> lese(i, i.rs1());
            default -> {
                lese(i, i.rs1());
                lese(i, i.rs2());
            }
        }
    }

    /** jal/jalr with rd = ra: remembers sp/s0-s11; the caller's t0-t6 are invalid in the callee. */
    void aufruf(Befehl i, int rueck, int ziel) {
        int[] werte = new int[ERHALTEN.length];
        for (int k = 0; k < ERHALTEN.length; k++) {
            werte[k] = x[ERHALTEN[k]];
        }
        String name = i.marke() != null ? i.marke() : markeAn(ziel);
        offen.push(new Aufruf(rueck, i.zeile(), name, werte));
        aufrufe++;
        for (int r : TEMPORAER) {
            ungueltig[r] = "bevor die Funktion " + name + " es selbst gesetzt hat. Beim Aufruf (Zeile " + i.zeile()
                    + ") ist sein Inhalt beliebig; Argumente kommen nur in a0-a7.";
        }
    }

    /** jalr zero, 0(ra): target after the call? sp/s0-s11 as at the call? Then t0-t6, a1-a7 are invalid. */
    void ruecksprung(Befehl i, int ziel) {
        Aufruf a = offen.peek();
        if (a == null) {
            return; // return from the main program: nothing to compare
        }
        if (ziel != a.rueck()) {
            int index = p.index(ziel);
            String wohin = index >= 0 ? " (Zeile " + p.befehle().get(index).zeile() + ")" : "";
            melde(i.zeile(), "ra", String.format("Ruecksprung nach 0x%08X", ziel) + wohin + " statt hinter den Aufruf von "
                    + a.name() + " in Zeile " + a.zeile() + String.format(" (0x%08X)", a.rueck())
                    + ". Vermutlich wurde ra vor einem weiteren Aufruf nicht gesichert und danach nicht wiederhergestellt.");
            return;
        }
        offen.pop();
        for (int k = 0; k < ERHALTEN.length; k++) {
            int r = ERHALTEN[k];
            if (x[r] == a.werte()[k]) {
                continue;
            }
            if (r == 2) {
                melde(i.zeile(), "sp", String.format("sp ist beim Ruecksprung aus %s 0x%08X, beim Aufruf in Zeile %d war es 0x%08X.",
                        a.name(), x[r], a.zeile(), a.werte()[k]) + " Der Stack muss vor dem Ruecksprung wieder freigegeben werden.");
            } else {
                melde(i.zeile(), RiscvParser.ABI[r], RiscvParser.ABI[r] + " hat beim Ruecksprung aus " + a.name() + " den Wert "
                        + x[r] + ", beim Aufruf in Zeile " + a.zeile() + " war es " + a.werte()[k]
                        + ". s-Register muss die Funktion auf dem Stack sichern und vor dem Ruecksprung wiederherstellen.");
            }
        }
        for (int r : RiscvMaschine.FLUECHTIG) {
            ungueltig[r] = "wurde aber seit dem Aufruf von " + a.name() + " in Zeile " + a.zeile()
                    + " nicht neu gesetzt. t0-t6 und a1-a7 darf jede Funktion veraendern: den Wert vor dem Aufruf"
                    + " auf dem Stack sichern oder in ein s-Register legen.";
        }
    }

    private void lese(Befehl i, int r) {
        if (ungueltig[r] != null) {
            String text = ungueltig[r];
            ungueltig[r] = null; // report the first use only
            melde(i.zeile(), RiscvParser.ABI[r], RiscvParser.ABI[r] + " wird gelesen, " + text);
        }
    }

    private void melde(int zeile, String art, String text) {
        if (gemeldet.add(zeile + ":" + art)) {
            verstoesse++;
            meldungen.add(Meldung.fehler(zeile, "Aufrufkonvention: " + text));
        }
    }

    /** First label with this address, otherwise the address itself. */
    private String markeAn(int adresse) {
        for (Map.Entry<String, Integer> e : p.marken().entrySet()) {
            if (e.getValue() == adresse) {
                return e.getKey();
            }
        }
        return String.format("0x%08X", adresse);
    }
}
