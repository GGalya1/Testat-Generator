package de.ro.testat.web;

import de.ro.testat.exercise.cpu.FsmBefehl;
import de.ro.testat.exercise.cpu.FsmKatalog;
import de.ro.testat.exercise.cpu.FsmSignale;
import de.ro.testat.exercise.cpu.FsmTrainer;

import java.util.ArrayList;
import java.util.List;

import static de.ro.testat.web.WebApi.json;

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
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"felder\":").append(FsmSignale.FELDER)
                .append(",\"maxZustaende\":").append(FsmTrainer.MAX_ZUSTAENDE)
                .append(",\"vorschlaege\":").append(liste(FsmSignale.vorschlaege()))
                .append(",\"gegeben\":[{\"name\":\"S0\",\"titel\":\"Fetch\",\"signale\":").append(liste(FsmSignale.FETCH))
                .append("},{\"name\":\"S1\",\"titel\":\"Decode\",\"signale\":").append(liste(FsmSignale.DECODE))
                .append("}],\"befehle\":[");
        List<FsmBefehl> befehle = FsmKatalog.befehle();
        for (int i = 0; i < befehle.size(); i++) {
            sb.append(i > 0 ? "," : "").append(befehl(befehle.get(i)));
        }
        return sb.append("],\"eigen\":{\"rd\":").append(bausteine(FsmKatalog.rdBausteine()))
                .append(",\"pc\":").append(bausteine(FsmKatalog.pcBausteine()))
                .append(",\"mem\":").append(bausteine(FsmKatalog.memBausteine())).append("}}").toString();
    }

    /** {@code {"ok":true,"id","gruppe","syntax","format","wirkung"}}; IllegalArgumentException mit Text bei Fehlern. */
    static String befehl(String id) {
        return "{\"ok\":true," + befehl(FsmKatalog.befehlOderFehler(id)).substring(1);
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
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"richtig\":").append(r.richtig())
                .append(",\"hinweis\":").append(r.hinweis() == null ? "null" : json(r.hinweis())).append(",\"eingabefehler\":[");
        for (int i = 0; i < r.eingabefehler().size(); i++) {
            FsmSignale.Eingabefehler f = r.eingabefehler().get(i);
            sb.append(i > 0 ? "," : "").append("{\"zustand\":").append(f.zustand()).append(",\"feld\":").append(f.feld())
                    .append(",\"text\":").append(json(f.text())).append('}');
        }
        sb.append("],\"ablauf\":[");
        for (int i = 0; i < r.ablauf().size(); i++) {
            sb.append(i > 0 ? "," : "").append(liste(r.ablauf().get(i)));
        }
        sb.append("],\"fehler\":");
        if (r.fehler() == null) {
            sb.append("null");
        } else {
            sb.append("{\"zustand\":").append(r.fehler().zustand()).append(",\"text\":").append(json(r.fehler().text()))
                    .append(",\"hinweise\":").append(liste(r.fehler().hinweise())).append('}');
        }
        return sb.append(",\"folge\":").append(liste(r.folge())).append('}').toString();
    }

    private static String befehl(FsmBefehl b) {
        return "{\"id\":" + json(b.id()) + ",\"gruppe\":" + json(b.gruppe().kennung()) + ",\"syntax\":" + json(b.syntax())
                + ",\"format\":" + json(b.format()) + ",\"wirkung\":" + json(b.wirkung()) + "}";
    }

    private static String bausteine(List<FsmKatalog.Baustein> bausteine) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < bausteine.size(); i++) {
            sb.append(i > 0 ? "," : "").append("{\"id\":").append(json(bausteine.get(i).id()))
                    .append(",\"text\":").append(json(bausteine.get(i).text())).append('}');
        }
        return sb.append(']').toString();
    }

    private static String liste(List<String> liste) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < liste.size(); i++) {
            sb.append(i > 0 ? "," : "").append(json(liste.get(i)));
        }
        return sb.append(']').toString();
    }
}
