package de.ro.testat.fsm;

import de.ro.testat.fsm.FsmDatapath.Cycle;
import de.ro.testat.fsm.FsmDatapath.Snapshot;
import de.ro.testat.fsm.FsmSignals.InputError;

import java.util.ArrayList;
import java.util.List;

/**
 * FSM trainer for the website ("Automat üben"): checks the states students enter after Fetch/Decode and
 * reports the first wrong state with hints. The generator exercises do not use this model.
 *
 * <p>Sources: [HH21, ch. 7], [KJH19]. See SOURCES.md.
 */
public final class FsmTrainer {

    /** Maximum number of states after Decode (also on the website). */
    public static final int MAX_ZUSTAENDE = 6;

    private FsmTrainer() {
    }

    /** First wrong place: state (0 = Z1; = number of states: states are missing) and the reasons, at least one. */
    public record Mistake(int zustand, List<String> gruende) {
    }

    /**
     * Result of the check. On input errors only those are set.
     *
     * @param ablauf  effects per state (register transfers)
     * @param fehler  first wrong place; zustand = number of states means: states are still missing
     * @param folge   what differs from the effect of the instruction at the end
     * @param hinweis if correct: hints (it can be shorter, or it only fits this one instruction), otherwise null
     */
    public record Evaluation(List<InputError> eingabefehler, List<List<String>> ablauf, boolean richtig, Mistake fehler,
                            List<String> folge, String hinweis) {

        static Evaluation eingabe(List<InputError> fehler) {
            return new Evaluation(fehler, List.of(), false, null, List.of(), null);
        }
    }

    /** The states of one attempt, computed: situation before each cycle, the cycles and the final situation. */
    private record Run(List<FsmSignals> signale, List<Snapshot> vorher, List<Cycle> takte, Snapshot ende) {

        static Run von(FsmInstruction b, List<FsmSignals> signale) {
            List<Snapshot> vorher = new ArrayList<>();
            List<Cycle> takte = new ArrayList<>();
            Snapshot l = FsmDatapath.nachDecode(b);
            for (FsmSignals s : signale) {
                vorher.add(l);
                Cycle t = FsmDatapath.takt(b, l, s);
                takte.add(t);
                l = t.nachher();
            }
            return new Run(signale, vorher, takte, l);
        }

        int n() {
            return takte.size();
        }

        boolean sauber() {
            for (Cycle t : takte) {
                if (!t.sauber()) {
                    return false;
                }
            }
            return true;
        }

        List<List<String>> wirkungen() {
            List<List<String>> w = new ArrayList<>();
            for (Cycle t : takte) {
                w.add(t.wirkungen());
            }
            return w;
        }
    }

    /**
     * Checks the states (1 to {@link #MAX_ZUSTAENDE}, up to 5 fields each; after the last one back to S0).
     * More states than needed are correct, with a hint.
     */
    public static Evaluation pruefen(FsmInstruction b, List<List<String>> felder) {
        List<InputError> ef = new ArrayList<>();
        if (felder.isEmpty() || felder.size() > MAX_ZUSTAENDE) {
            ef.add(new InputError(-1, -1, "Nach Decode sind 1 bis " + MAX_ZUSTAENDE + " Zustände möglich, nicht " + felder.size() + "."));
            return Evaluation.eingabe(ef);
        }
        List<FsmSignals> signale = new ArrayList<>();
        for (int i = 0; i < felder.size(); i++) {
            signale.add(FsmSignals.lesen(i, felder.get(i), ef));
        }
        if (!ef.isEmpty()) {
            return Evaluation.eingabe(ef);
        }
        Run lauf = Run.von(b, signale);
        if (lauf.sauber() && FsmDatapath.fertig(b, lauf.ende())) {
            return new Evaluation(ef, lauf.wirkungen(), true, null, List.of(), hinweis(b, lauf));
        }
        return new Evaluation(ef, lauf.wirkungen(), false, fehler(b, lauf), FsmFeedback.folge(b, lauf.ende(), lauf.sauber()), null);
    }

    /** What to know about a correct solution, null = nothing. */
    private static String hinweis(FsmInstruction b, Run lauf) {
        List<String> h = new ArrayList<>();
        int min = b.zustaende();
        if (lauf.n() > min) {
            h.add("Es geht auch mit " + min + (min == 1 ? " Zustand" : " Zuständen")
                    + " nach Decode. Im Testat ist die kürzeste Folge gefragt.");
        }
        for (int i = 0; i < lauf.n() && b.rechnetNachFunct(); i++) {
            String aluOp = lauf.signale().get(i).aluOp();
            if (!"10".equals(aluOp) && lauf.takte().get(i).alu().gleich(b.ziel().rd())) {
                h.add(FsmFeedback.festeOperation(b, aluOp));
                break;
            }
        }
        return h.isEmpty() ? null : String.join(" ", h);
    }

    /**
     * First wrong state: a rule is broken or something wrong is written, the effect is no longer reachable,
     * or (to find the cause earlier) the shortest path was left. Otherwise only states are missing.
     */
    private static Mistake fehler(FsmInstruction b, Run lauf) {
        FsmSearch suche = new FsmSearch(b);
        int n = lauf.n();
        int lang = Math.max(n, b.zustaende());
        int definit = -1, verloren = -1, umweg = -1;
        for (int i = 0; i < n; i++) {
            Cycle t = lauf.takte().get(i);
            if (umweg < 0 && (!t.sauber() || !suche.erreichbar(t.nachher(), lang - 1 - i))) {
                umweg = i;
            }
            if (!t.sauber()) {
                definit = i;
                break;
            }
            if (!suche.erreichbar(t.nachher(), MAX_ZUSTAENDE - 1 - i)) {
                verloren = i;
                break;
            }
        }
        int fehlerBei = definit >= 0 ? definit : verloren;
        if (fehlerBei < 0 && umweg < 0) {
            return new Mistake(n, List.of("Bis Z" + n + " stimmt alles, es fehlt noch mindestens ein Zustand."));
        }
        int k = fehlerBei < 0 || (umweg >= 0 && umweg < fehlerBei) ? umweg : fehlerBei;
        int rest = (k == fehlerBei && definit < 0 ? MAX_ZUSTAENDE : lang) - 1 - k;
        List<String> gruende = new ArrayList<>(FsmFeedback.hinweise(b, suche, lauf.vorher().get(k), lauf.signale().get(k),
                lauf.takte().get(k), Math.max(rest, 0), k == 0));
        if (fehlerBei < 0) {
            gruende.add("So braucht " + b.wer() + " mehr Zustände als nötig.");
        } else if (gruende.isEmpty()) {
            gruende.add("Danach lässt sich die Wirkung von " + b.wem() + " nicht mehr erreichen.");
        }
        return new Mistake(k, gruende);
    }
}
