package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.cpu.FsmDatenpfad.Lage;
import de.ro.testat.exercise.cpu.FsmDatenpfad.Takt;
import de.ro.testat.exercise.cpu.FsmSignale.Eingabefehler;

import java.util.ArrayList;
import java.util.List;

/**
 * Automaten-Trainer fuer die Webseite ("Automat üben"): Studierende waehlen einen Befehl ({@link FsmKatalog}),
 * legen nach Fetch (S0) und Decode (S1) Zustaende an, fuellen sie mit Steuersignalen ({@link FsmSignale}) und
 * bekommen beim Pruefen die erste fehlerhafte Stelle, Hinweise ({@link FsmRueckmeldung}) und die Folgen.
 *
 * <p>Gerechnet wird im symbolischen Datenpfad ({@link FsmDatenpfad}); ob die Wirkung noch erreichbar ist, sagt
 * die Suche ({@link FsmSuche}). Die Generator-Aufgaben benutzen dieses Modell nicht. Kontrolle: FsmTrainerTest
 * (Zahl der Zustaende wie in der Vorlesung und in mehrtakt-neu, Gegenprobe mit einer Simulation mit Zahlen).
 */
public final class FsmTrainer {

    /** Hoechstens so viele Zustaende nach Decode (auch auf der Seite). */
    public static final int MAX_ZUSTAENDE = 6;

    private FsmTrainer() {
    }

    /** Erste fehlerhafte Stelle: Zustand (0 = Z1; = Zahl der Zustaende: es fehlen Zustaende), Text und Hinweise. */
    public record Fehler(int zustand, String text, List<String> hinweise) {
    }

    /**
     * Ergebnis der Pruefung. Bei Eingabefehlern sind nur diese gesetzt.
     *
     * @param ablauf  Wirkungen je Zustand (Registertransfers)
     * @param fehler  erste fehlerhafte Stelle; zustand = Zahl der Zustaende heisst: es fehlen noch Zustaende
     * @param folge   was am Ende anders ist als die Wirkung des Befehls
     * @param hinweis bei richtig: Hinweis, dass es kuerzer geht, sonst null
     */
    public record Bewertung(List<Eingabefehler> eingabefehler, List<List<String>> ablauf, boolean richtig, Fehler fehler,
                            List<String> folge, String hinweis) {

        static Bewertung eingabe(List<Eingabefehler> fehler) {
            return new Bewertung(fehler, List.of(), false, null, List.of(), null);
        }
    }

    public static String zustandName(int i) {
        return "Z" + (i + 1) + " (Takt " + (i + 3) + ")";
    }

    /** Die Zustaende eines Versuchs, durchgerechnet: Lage vor jedem Takt, die Takte und die Lage am Ende. */
    private record Lauf(List<FsmSignale> signale, List<Lage> vorher, List<Takt> takte, Lage ende) {

        static Lauf von(FsmBefehl b, List<FsmSignale> signale) {
            List<Lage> vorher = new ArrayList<>();
            List<Takt> takte = new ArrayList<>();
            Lage l = FsmDatenpfad.nachDecode(b);
            for (FsmSignale s : signale) {
                vorher.add(l);
                Takt t = FsmDatenpfad.takt(b, l, s);
                takte.add(t);
                l = t.nachher();
            }
            return new Lauf(signale, vorher, takte, l);
        }

        int n() {
            return takte.size();
        }

        boolean sauber() {
            for (Takt t : takte) {
                if (!t.sauber()) {
                    return false;
                }
            }
            return true;
        }

        List<List<String>> wirkungen() {
            List<List<String>> w = new ArrayList<>();
            for (Takt t : takte) {
                w.add(t.wirkungen());
            }
            return w;
        }
    }

    /**
     * Prueft die Zustaende (1 bis {@link #MAX_ZUSTAENDE}, je Zustand bis zu 5 Felder, Reihenfolge Z1, Z2, ...;
     * nach dem letzten geht es zurueck zu S0). Mehr Zustaende als noetig sind richtig, mit Hinweis.
     */
    public static Bewertung pruefen(FsmBefehl b, List<List<String>> felder) {
        List<Eingabefehler> ef = new ArrayList<>();
        if (felder.isEmpty() || felder.size() > MAX_ZUSTAENDE) {
            ef.add(new Eingabefehler(-1, -1, "Nach Decode sind 1 bis " + MAX_ZUSTAENDE + " Zustände möglich, nicht " + felder.size() + "."));
            return Bewertung.eingabe(ef);
        }
        List<FsmSignale> signale = new ArrayList<>();
        for (int i = 0; i < felder.size(); i++) {
            signale.add(FsmSignale.lesen(i, felder.get(i), ef));
        }
        if (!ef.isEmpty()) {
            return Bewertung.eingabe(ef);
        }
        Lauf lauf = Lauf.von(b, signale);
        if (lauf.sauber() && FsmDatenpfad.fertig(b, lauf.ende())) {
            int min = b.zustaende();
            String hinweis = lauf.n() > min ? "Richtig – es geht aber auch mit " + min + (min == 1 ? " Zustand" : " Zuständen")
                    + " nach Decode. Im Testat ist die kürzeste Folge gefragt." : null;
            return new Bewertung(ef, lauf.wirkungen(), true, null, List.of(), hinweis);
        }
        return new Bewertung(ef, lauf.wirkungen(), false, fehler(b, lauf), FsmRueckmeldung.folge(b, lauf.ende(), lauf.sauber()), null);
    }

    /**
     * Die erste fehlerhafte Stelle. Gesucht wird: definit (Regel verletzt, etwas Falsches geschrieben), verloren
     * (Wirkung nicht mehr erreichbar, auch nicht mit weiteren Zustaenden bis {@link #MAX_ZUSTAENDE}) und - um die
     * Ursache frueher zu finden - Umweg (nicht mehr auf dem kuerzesten Weg, insgesamt max(n, minimal) Zustaende).
     * Ohne definiten oder verlorenen Zustand fehlen nur Zustaende.
     */
    private static Fehler fehler(FsmBefehl b, Lauf lauf) {
        FsmSuche suche = new FsmSuche(b);
        int n = lauf.n();
        int lang = Math.max(n, b.zustaende());
        int definit = -1, verloren = -1, umweg = -1;
        for (int i = 0; i < n; i++) {
            Takt t = lauf.takte().get(i);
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
            return new Fehler(n, "Bis hierher passt alles, aber nach Z" + n + " ist die Wirkung von " + b.wem()
                    + " noch nicht vollständig. Es fehlt mindestens ein Zustand (nach dem letzten Zustand geht es zurück zu S0).",
                    List.of());
        }
        if (fehlerBei < 0) {
            String text = "Hier geht es nicht mehr auf dem kürzesten Weg weiter – die Wirkung von " + b.wem()
                    + " ist so nur noch mit zusätzlichen Zuständen erreichbar.";
            return stelle(b, suche, lauf, umweg, text, lang - 1 - umweg, false);
        }
        int k = umweg >= 0 && umweg < fehlerBei ? umweg : fehlerBei;
        Takt t = lauf.takte().get(k);
        if (k < fehlerBei) {
            return stelle(b, suche, lauf, k, "Danach lässt sich die Wirkung von " + b.wem() + " in den übrigen Zuständen nicht mehr "
                    + "erreichen.", lang - 1 - k, true);
        }
        if (!t.verstoesse().isEmpty()) {
            return stelle(b, suche, lauf, k, t.verstoesse().get(0), lang - 1 - k, true);
        }
        if (!t.falsch().isEmpty()) {
            return stelle(b, suche, lauf, k, t.falsch().get(0), lang - 1 - k, true);
        }
        return stelle(b, suche, lauf, k, "Danach lässt sich die Wirkung von " + b.wem() + " nicht mehr erreichen – auch nicht mit "
                + "weiteren Zuständen.", MAX_ZUSTAENDE - 1 - k, true);
    }

    /** Fehler im Zustand k mit Text und Hinweisen (ohne den Text selbst, wenn er schon oben steht). */
    private static Fehler stelle(FsmBefehl b, FsmSuche suche, Lauf lauf, int k, String text, int rest, boolean ohneText) {
        List<String> hinweise = FsmRueckmeldung.hinweise(b, suche, lauf.vorher().get(k), lauf.signale().get(k),
                lauf.takte().get(k), Math.max(rest, 0), k == 0);
        if (ohneText) {
            hinweise.remove(text);
        }
        return new Fehler(k, "Erster Fehler in " + zustandName(k) + ": " + text, hinweise);
    }
}
