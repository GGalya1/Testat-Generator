package de.ro.testat.fsm;

import de.ro.testat.exercise.cpu.Datapath;
import de.ro.testat.fsm.FsmBefehl.Ziel;
import de.ro.testat.fsm.FsmDatenpfad.Lage;
import de.ro.testat.fsm.FsmDatenpfad.Takt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Search for the FSM trainer: is the effect still reachable within the remaining states? Only sensible
 * states are tried (like {@link Datapath#shortest}); results are memoized.
 *
 * <p>Sources: [Korf85], [CLRS22, ch. 14]. See QUELLEN.md.
 */
public final class FsmSuche {

    private static final String[] WERTE = {"00", "01", "10"};

    private final FsmBefehl b;
    private final Set<String> nuetzlich;
    private final Map<String, Boolean> gemerkt = new HashMap<>();

    FsmSuche(FsmBefehl b) {
        this.b = b;
        this.nuetzlich = b.ziel().teile();
    }

    /** Minimal number of states after Decode, 0 = not possible within {@link FsmTrainer#MAX_ZUSTAENDE}. */
    static int minimaleZustaende(FsmBefehl b) {
        FsmSuche suche = new FsmSuche(b);
        for (int n = 1; n <= FsmTrainer.MAX_ZUSTAENDE; n++) {
            if (suche.erreichbar(FsmDatenpfad.nachDecode(b), n)) {
                return n;
            }
        }
        return 0;
    }

    /**
     * One correct assignment of the states (the first found, at most {@link FsmSignale#FELDER} signals each).
     * For tests and the JS/JVM comparison; the website never shows a solution.
     */
    public static List<List<String>> eineLoesung(FsmBefehl b) {
        List<FsmSignale> weg = new FsmSuche(b).loesung(b.zustaende());
        if (weg == null) {
            throw new IllegalStateException("Keine Loesung mit hoechstens " + FsmSignale.FELDER + " Signalen je Zustand fuer " + b.id());
        }
        List<List<String>> out = new ArrayList<>();
        for (FsmSignale s : weg) {
            out.add(s.schreibweise());
        }
        while (out.size() < b.zustaende()) {
            out.add(List.of());
        }
        return out;
    }

    /** Is the effect reachable from l in at most rest states (without errors)? */
    boolean erreichbar(Lage l, int rest) {
        if (FsmDatenpfad.fertig(b, l)) {
            return true;
        }
        if (rest == 0) {
            return false;
        }
        String key = l.key() + "#" + rest;
        Boolean bekannt = gemerkt.get(key);
        if (bekannt != null) {
            return bekannt;
        }
        boolean ja = false;
        for (FsmSignale o : optionen(l)) {
            Takt t = FsmDatenpfad.takt(b, l, o);
            if (t.sauber() && erreichbar(t.nachher(), rest - 1)) {
                ja = true;
                break;
            }
        }
        gemerkt.put(key, ja);
        return ja;
    }

    /** States that continue correctly from l (effect still reachable in rest states). */
    List<FsmSignale> passende(Lage l, int rest) {
        List<FsmSignale> out = new ArrayList<>();
        if (FsmDatenpfad.fertig(b, l)) {
            out.add(FsmSignale.LEER);
            return out;
        }
        for (FsmSignale o : optionen(l)) {
            Takt t = FsmDatenpfad.takt(b, l, o);
            if (t.sauber() && erreichbar(t.nachher(), rest)) {
                out.add(o);
            }
        }
        return out;
    }

    /** A sequence of at most n states that fits into the fields, or null. */
    List<FsmSignale> loesung(int n) {
        List<FsmSignale> weg = new ArrayList<>();
        return loesung(FsmDatenpfad.nachDecode(b), n, weg) ? weg : null;
    }

    private boolean loesung(Lage l, int rest, List<FsmSignale> weg) {
        if (FsmDatenpfad.fertig(b, l)) {
            return true;
        }
        if (rest == 0 || !erreichbar(l, rest)) {
            return false;
        }
        for (FsmSignale o : optionen(l)) {
            if (o.schreibweise().size() > FsmSignale.FELDER) {
                continue;
            }
            Takt t = FsmDatenpfad.takt(b, l, o);
            if (t.sauber() && erreichbar(t.nachher(), rest - 1)) {
                weg.add(o);
                if (loesung(t.nachher(), rest - 1, weg)) {
                    return true;
                }
                weg.remove(weg.size() - 1);
            }
        }
        return false;
    }

    /** Sensible states from l (only needed signals), in fixed order. */
    List<FsmSignale> optionen(Lage l) {
        List<FsmSignale> alus = new ArrayList<>();
        alus.add(null);
        for (String a : WERTE) {
            for (String bb : WERTE) {
                for (String op : WERTE) {
                    FsmWert v = FsmWert.alu(FsmDatenpfad.operation(b, op), FsmDatenpfad.srcA(l, a), FsmDatenpfad.srcB(b, l, bb));
                    if (v.bekannt() && nuetzlich.contains(v.key)) {
                        alus.add(FsmSignale.nurAlu(a, bb, op));
                    }
                }
            }
        }
        List<FsmSignale> out = new ArrayList<>();
        for (FsmSignale alu : alus) {
            FsmSignale nurAlu = alu == null ? FsmSignale.LEER : alu;
            if (alu != null) {
                out.add(alu);
            }
            mitResult(l, nurAlu, alu != null, out);
        }
        return out;
    }

    /** For one ALU choice all sensible uses of Result (read, register, PC, memory, branch). */
    private void mitResult(Lage l, FsmSignale nurAlu, boolean mitAlu, List<FsmSignale> out) {
        Ziel z = b.ziel();
        FsmWert v = FsmDatenpfad.aluWert(b, l, nurAlu);
        for (String res : WERTE) {
            if (res.equals("10") && !mitAlu) {
                continue;
            }
            FsmWert r = res.equals("00") ? l.aluOut() : res.equals("01") ? l.data() : v;
            if (!r.bekannt()) {
                continue;
            }
            boolean ueberReg = !res.equals("10"); // ALUResult only directly into the PC
            boolean lesen = ueberReg && nuetzlich.contains(FsmWert.mem(r).key);
            boolean reg = ueberReg && b.hatRd() && z.rd() != null && r.gleich(z.rd()) && !(l.rdSchreiben() > 0 && z.rd().gleich(l.rd()));
            boolean pcu = z.pc() != null && !z.bedingterSprung() && r.gleich(z.pc()) && !l.pcReg().gleich(z.pc());
            boolean mem = ueberReg && z.memAdr() != null && l.memSchreiben() == 0 && r.gleich(z.memAdr()) && l.wd().gleich(z.memWert());
            boolean br = mitAlu && z.bedingterSprung() && FsmWert.wenn(v, r, l.pcReg()).gleich(z.pc());
            for (int m = 1; m < 32; m++) {
                boolean le = (m & 1) != 0, rw = (m & 2) != 0, pu = (m & 4) != 0, mw = (m & 8) != 0, bra = (m & 16) != 0;
                if ((le && !lesen) || (rw && !reg) || (pu && !pcu) || (mw && !mem) || (bra && !br) || (le && mw)) {
                    continue;
                }
                out.add(new FsmSignale(nurAlu.srcA(), nurAlu.srcB(), nurAlu.aluOp(), res, le || mw ? "1" : null,
                        false, pu, bra, rw, mw));
            }
        }
    }
}
