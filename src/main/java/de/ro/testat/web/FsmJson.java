package de.ro.testat.web;

import de.ro.testat.fsm.FsmCatalog;
import de.ro.testat.fsm.FsmInstruction;
import de.ro.testat.fsm.FsmSignals;
import de.ro.testat.fsm.FsmTrainer;

import java.util.ArrayList;
import java.util.List;

/**
 * JSON for the page "Automat üben" (web/fsm-trainer.js); exports are in {@link WebApi}.
 * Errors are returned as {@code {"ok":false,"fehler":"..."}}.
 */
final class FsmJson {

    private FsmJson() {
    }

    /**
     * {@code {"ok":true,"felder":5,"maxZustaende":6,"vorschlaege":[...],"gegeben":[{"name","titel","signale":[...]}],
     * "befehle":[{"id","gruppe","syntax","format","wirkung"}],"eigen":{"rd":[{"id","text"}],"pc":[...],"mem":[...]}}}.
     * The minimal number of states is deliberately not included (part of the exercise).
     */
    static String katalog() {
        Json j = new Json().objekt().feld("ok", true)
                .feld("felder", FsmSignals.FELDER)
                .feld("maxZustaende", FsmTrainer.MAX_ZUSTAENDE)
                .feld("vorschlaege", FsmSignals.vorschlaege())
                .name("gegeben").liste()
                .objekt().feld("name", "S0").feld("titel", "Fetch").feld("signale", FsmSignals.FETCH).ende()
                .objekt().feld("name", "S1").feld("titel", "Decode").feld("signale", FsmSignals.DECODE).ende()
                .ende()
                .name("befehle").liste();
        for (FsmInstruction b : FsmCatalog.befehle()) {
            befehl(j.objekt(), b).ende();
        }
        j.ende().name("eigen").objekt();
        bausteine(j.name("rd"), FsmCatalog.rdBausteine());
        bausteine(j.name("pc"), FsmCatalog.pcBausteine());
        bausteine(j.name("mem"), FsmCatalog.memBausteine());
        return j.ende().ende().toString();
    }

    /** {@code {"ok":true,"id","gruppe","syntax","format","wirkung"}}; IllegalArgumentException with text on errors. */
    static String befehl(String id) {
        return befehl(new Json().objekt().feld("ok", true), FsmCatalog.befehlOderFehler(id)).ende().toString();
    }

    /**
     * Checks an input: states separated by line breaks, fields of a state by tabs.
     * {@code {"ok":true,"richtig","hinweis","eingabefehler":[{"zustand","feld","text"}],"ablauf":[[...]],
     * "fehler":{"zustand","gruende":[...]} or null,"folge":[...]}}
     */
    static String pruefen(String befehl, String eingabe) {
        FsmInstruction b = FsmCatalog.befehlOderFehler(befehl);
        List<List<String>> felder = new ArrayList<>();
        // do not trim: empty states at the start or end are tabs and line breaks
        for (String zustand : (eingabe == null ? "" : eingabe).split("\n", -1)) {
            felder.add(List.of(zustand.split("\t", -1)));
        }
        FsmTrainer.Evaluation r = FsmTrainer.pruefen(b, felder);
        Json j = new Json().objekt().feld("ok", true).feld("richtig", r.richtig()).feld("hinweis", r.hinweis())
                .name("eingabefehler").liste();
        for (FsmSignals.InputError f : r.eingabefehler()) {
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
            j.objekt().feld("zustand", r.fehler().zustand()).feld("gruende", r.fehler().gruende()).ende();
        }
        return j.feld("folge", r.folge()).ende().toString();
    }

    /** Fields of an instruction into the open object. */
    private static Json befehl(Json j, FsmInstruction b) {
        return j.feld("id", b.id()).feld("gruppe", b.gruppe().kennung()).feld("syntax", b.syntax())
                .feld("format", b.format()).feld("wirkung", b.wirkung());
    }

    private static void bausteine(Json j, List<FsmCatalog.BuildingBlock> bausteine) {
        j.liste();
        for (FsmCatalog.BuildingBlock b : bausteine) {
            j.objekt().feld("id", b.id()).feld("text", b.text()).ende();
        }
        j.ende();
    }
}
