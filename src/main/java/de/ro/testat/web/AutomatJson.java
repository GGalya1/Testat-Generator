package de.ro.testat.web;

import de.ro.testat.exercise.cpu.FsmBefehl;
import de.ro.testat.exercise.cpu.FsmKatalog;
import de.ro.testat.exercise.cpu.FsmSignale;
import de.ro.testat.exercise.cpu.FsmTrainer;

import java.util.ArrayList;
import java.util.List;

/**
 * JSON fuer die Seite "Automat üben" (web/automat.js); die Exporte stehen in {@link WebApi}
 * (fsmKatalog, fsmBefehl, fsmPruefen). Fehler gehen als {@code {"ok":false,"fehler":"..."}} zurueck.
 */
final class AutomatJson {

    private AutomatJson() {
    }

    /**
     * {@code {"ok":true,"felder":5,"maxZustaende":6,"vorschlaege":[...],"gegeben":[{"name","titel","signale":[...]}],
     * "befehle":[{"id","gruppe","syntax","format","wirkung"}],"eigen":{"rd":[{"id","text"}],"pc":[...],"mem":[...]}}}.
     * Die kleinste Zahl der Zustaende steht bewusst nicht darin (gehoert zur Aufgabe).
     */
    static String katalog() {
        Json j = new Json().objekt().feld("ok", true)
                .feld("felder", FsmSignale.FELDER)
                .feld("maxZustaende", FsmTrainer.MAX_ZUSTAENDE)
                .feld("vorschlaege", FsmSignale.vorschlaege())
                .name("gegeben").liste()
                .objekt().feld("name", "S0").feld("titel", "Fetch").feld("signale", FsmSignale.FETCH).ende()
                .objekt().feld("name", "S1").feld("titel", "Decode").feld("signale", FsmSignale.DECODE).ende()
                .ende()
                .name("befehle").liste();
        for (FsmBefehl b : FsmKatalog.befehle()) {
            befehl(j.objekt(), b).ende();
        }
        j.ende().name("eigen").objekt();
        bausteine(j.name("rd"), FsmKatalog.rdBausteine());
        bausteine(j.name("pc"), FsmKatalog.pcBausteine());
        bausteine(j.name("mem"), FsmKatalog.memBausteine());
        return j.ende().ende().toString();
    }

    /** {@code {"ok":true,"id","gruppe","syntax","format","wirkung"}}; IllegalArgumentException mit Text bei Fehlern. */
    static String befehl(String id) {
        return befehl(new Json().objekt().feld("ok", true), FsmKatalog.befehlOderFehler(id)).ende().toString();
    }

    /**
     * Prueft eine Eingabe: Zustaende durch Zeilenumbruch getrennt, die Felder eines Zustands durch Tabulator.
     * {@code {"ok":true,"richtig","hinweis","eingabefehler":[{"zustand","feld","text"}],"ablauf":[[...]],
     * "fehler":{"zustand","text","hinweise":[...]} oder null,"folge":[...]}}
     */
    static String pruefen(String befehl, String eingabe) {
        FsmBefehl b = FsmKatalog.befehlOderFehler(befehl);
        List<List<String>> felder = new ArrayList<>();
        // nicht trimmen: leere Zustaende am Anfang oder Ende sind Tabulatoren und Zeilenumbrueche
        for (String zustand : (eingabe == null ? "" : eingabe).split("\n", -1)) {
            felder.add(List.of(zustand.split("\t", -1)));
        }
        FsmTrainer.Bewertung r = FsmTrainer.pruefen(b, felder);
        Json j = new Json().objekt().feld("ok", true).feld("richtig", r.richtig()).feld("hinweis", r.hinweis())
                .name("eingabefehler").liste();
        for (FsmSignale.Eingabefehler f : r.eingabefehler()) {
            j.objekt().feld("zustand", f.zustand()).feld("feld", f.feld()).feld("text", f.text()).ende();
        }
        j.ende().name("ablauf").liste();
        for (List<String> zustand : r.ablauf()) {
            j.werte(zustand);
        }
        j.ende().name("fehler");
        if (r.fehler() == null) {
            j.roh("null");
        } else {
            j.objekt().feld("zustand", r.fehler().zustand()).feld("text", r.fehler().text())
                    .feld("hinweise", r.fehler().hinweise()).ende();
        }
        return j.feld("folge", r.folge()).ende().toString();
    }

    /** Felder eines Befehls in das offene Objekt. */
    private static Json befehl(Json j, FsmBefehl b) {
        return j.feld("id", b.id()).feld("gruppe", b.gruppe().kennung()).feld("syntax", b.syntax())
                .feld("format", b.format()).feld("wirkung", b.wirkung());
    }

    private static void bausteine(Json j, List<FsmKatalog.Baustein> bausteine) {
        j.liste();
        for (FsmKatalog.Baustein b : bausteine) {
            j.objekt().feld("id", b.id()).feld("text", b.text()).ende();
        }
        j.ende();
    }
}
