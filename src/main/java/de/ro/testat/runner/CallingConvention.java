package de.ro.testat.runner;

import de.ro.testat.runner.RiscvParser.Instruction;
import de.ro.testat.runner.RiscvParser.Program;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks the calling convention during a run (--streng) and reports each violation once with its line.
 * Registers are not changed.
 *
 * <p>Sources: [RV-psABI], [Lindig05]. See SOURCES.md.
 */
final class CallingConvention {

    /** Must be preserved by a function: sp, s0-s11. */
    private static final int[] ERHALTEN = {2, 8, 9, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27};
    /** t0-t6: undefined on entry to a function. */
    private static final int[] TEMPORAER = {5, 6, 7, 28, 29, 30, 31};

    /**
     * Why the value of a register must not be used. callers = it still holds a value of the caller: the function may
     * save it on the stack and restore it (not necessary for t0-t6, but allowed).
     */
    private record Invalid(String reason, boolean callers) {
    }

    /** Open call: return address, line, function name, sp/s0-s11 at the call. */
    private record Call(int rueck, int zeile, String name, int[] werte) {
    }

    private final Program p;
    /** Machine registers (same array, read only). */
    private final int[] x;
    /** Knows why ra is wrong. */
    private final CallTracker calls;
    private final List<Message> meldungen;

    private final ArrayDeque<Call> offen = new ArrayDeque<>();
    private int aufrufe;
    private int verstoesse;
    /** Per register: why its value must not be used now (null = fine). */
    private final Invalid[] ungueltig = new Invalid[32];
    /** Violations already reported (line + kind), so a loop does not repeat them. */
    private final Set<String> gemeldet = new HashSet<>();

    CallingConvention(Program p, int[] x, CallTracker calls, List<Message> meldungen) {
        this.p = p;
        this.x = x;
        this.calls = calls;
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
    void vorDemBefehl(Instruction i) {
        for (int r : RegisterUse.read(i)) {
            lese(i, r);
        }
    }

    /** jal/jalr with rd = ra: remembers sp/s0-s11; the caller's t0-t6 are invalid in the callee. */
    void aufruf(Instruction i, int rueck, int ziel) {
        int[] werte = new int[ERHALTEN.length];
        for (int k = 0; k < ERHALTEN.length; k++) {
            werte[k] = x[ERHALTEN[k]];
        }
        String name = i.marke() != null ? i.marke() : markeAn(ziel);
        offen.push(new Call(rueck, i.zeile(), name, werte));
        aufrufe++;
        for (int r : TEMPORAER) {
            ungueltig[r] = new Invalid("bevor die Funktion " + name + " es selbst gesetzt hat. Beim Aufruf (Zeile " + i.zeile()
                    + ") ist sein Inhalt beliebig; Argumente kommen nur in a0-a7.", true);
        }
    }

    /** jalr zero, 0(ra): target after the call? sp/s0-s11 as at the call? Then t0-t6, a1-a7 are invalid. */
    void ruecksprung(Instruction i, int ziel) {
        Call a = offen.peek();
        if (a == null) {
            return; // return from the main program: nothing to compare
        }
        if (ziel != a.rueck()) {
            int index = p.index(ziel);
            String wohin = index >= 0 ? " (Zeile " + p.befehle().get(index).zeile() + ")" : "";
            melde(i.zeile(), "ra", String.format("Rücksprung nach 0x%08X", ziel) + wohin + " statt hinter den Aufruf von "
                    + a.name() + " in Zeile " + a.zeile() + String.format(" (0x%08X)", a.rueck())
                    + ". " + calls.reason(i).text());
            return;
        }
        offen.pop();
        for (int k = 0; k < ERHALTEN.length; k++) {
            int r = ERHALTEN[k];
            if (x[r] == a.werte()[k]) {
                continue;
            }
            if (r == 2) {
                if (calls.movedByOthers(x[r] - a.werte()[k])) {
                    continue; // already reported for the function called inside
                }
                melde(i.zeile(), "sp", String.format("sp ist beim Rücksprung aus %s 0x%08X, beim Aufruf in Zeile %d war es 0x%08X.",
                        a.name(), x[r], a.zeile(), a.werte()[k]) + " Der Stack muss vor dem Rücksprung wieder freigegeben werden.");
            } else {
                melde(i.zeile(), RiscvParser.ABI[r], RiscvParser.ABI[r] + " hat beim Rücksprung aus " + a.name() + " den Wert "
                        + x[r] + ", beim Aufruf in Zeile " + a.zeile() + " war es " + a.werte()[k]
                        + ". s-Register muss die Funktion auf dem Stack sichern und vor dem Rücksprung wiederherstellen.");
            }
        }
        for (int r : RiscvMachine.FLUECHTIG) {
            ungueltig[r] = new Invalid("wurde aber seit dem Aufruf von " + a.name() + " in Zeile " + a.zeile()
                    + " nicht neu gesetzt. t0-t6 und a1-a7 darf jede Funktion verändern: den Wert vor dem Aufruf"
                    + " auf dem Stack sichern oder in ein s-Register legen.", false);
        }
    }

    /** A function wrote to the stack space of another one, see {@link CallTracker#lostValue}. */
    void lostValue(CallTracker.Reason reason) {
        melde(reason.line(), "stack", reason.here());
    }

    private void lese(Instruction i, int r) {
        Invalid invalid = ungueltig[r];
        if (invalid == null || invalid.callers() && RegisterUse.saves(i, r)) {
            return;
        }
        ungueltig[r] = null; // report the first use only
        melde(i.zeile(), RiscvParser.ABI[r], RiscvParser.ABI[r] + " wird gelesen, " + invalid.reason());
    }

    private void melde(int zeile, String art, String text) {
        if (gemeldet.add(zeile + ":" + art)) {
            verstoesse++;
            meldungen.add(Message.fehler(zeile, "Aufrufkonvention: " + text));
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
