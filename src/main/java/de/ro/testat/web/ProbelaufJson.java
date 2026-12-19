package de.ro.testat.web;

import de.ro.testat.probelauf.Bericht;
import de.ro.testat.probelauf.Meldung;
import de.ro.testat.probelauf.RiscvMaschine;

/** JSON answer for "Code ausprobieren"; the page turns it into tables (web/probelauf.js). */
final class ProbelaufJson {

    private ProbelaufJson() {
    }

    /**
     * {@code {"ok":true,"sprache":"asm"|"c","erkannt":bool,"fehler":bool,"syntax","ablauf","konvention",
     * "meldungen":[{"fehler":bool,"zeile","text","code"}],"ausgabe","rueckgabe","variablen":[{"name","wert"}],
     * "register":[{"name","nummer","wert"}],"speicher":[{"adresse","wert"}],"speicherRest",
     * "schritte":[{"adresse","zeile","befehl","aenderungen":[{"ziel","alt","neu"}]}],"gekuerzt":bool}}; see {@link Bericht}
     */
    static String bericht(Bericht b, String sprache, boolean erkannt) {
        Json j = new Json().objekt().feld("ok", true).feld("sprache", sprache).feld("erkannt", erkannt)
                .feld("fehler", b.fehler()).feld("syntax", b.syntax()).feld("ablauf", b.ablauf())
                .feld("konvention", b.konvention()).name("meldungen").liste();
        for (Meldung m : b.meldungen()) {
            j.objekt().feld("fehler", m.art() == Meldung.Art.FEHLER).feld("zeile", m.zeile()).feld("text", m.text())
                    .feld("code", m.quelltext(b.quelle())).ende();
        }
        j.ende().feld("ausgabe", b.ausgabe())
                .feld("rueckgabe", b.rueckgabe() == null ? null : b.rueckgabe().toString());
        if (b.variablen() != null) {
            j.name("variablen").liste();
            b.variablen().forEach((name, wert) -> j.objekt().feld("name", name).feld("wert", wert).ende());
            j.ende();
        }
        if (b.register() != null) {
            j.name("register").liste();
            for (Bericht.Register r : b.register()) {
                j.objekt().feld("name", r.name()).feld("nummer", r.nummer()).feld("wert", r.wert()).ende();
            }
            j.ende();
        }
        j.name("speicher").liste();
        for (Bericht.Wort w : b.speicher()) {
            j.objekt().feld("adresse", w.adresse()).feld("wert", w.wert()).ende();
        }
        j.ende().feld("speicherRest", b.speicherRest()).name("schritte").liste();
        for (RiscvMaschine.Schritt s : b.schritte()) {
            j.objekt().feld("adresse", s.adresse()).feld("zeile", s.zeile()).feld("befehl", s.befehl())
                    .name("aenderungen").liste();
            for (RiscvMaschine.Aenderung a : s.aenderungen()) {
                j.objekt().feld("ziel", a.ziel()).feld("alt", a.alt()).feld("neu", a.neu()).ende();
            }
            j.ende().ende();
        }
        return j.ende().feld("gekuerzt", b.gekuerzt()).ende().toString();
    }
}
