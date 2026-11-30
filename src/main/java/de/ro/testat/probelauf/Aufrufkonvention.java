package de.ro.testat.probelauf;

import de.ro.testat.probelauf.RiscvParser.Befehl;
import de.ro.testat.probelauf.RiscvParser.Programm;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Prueft waehrend eines Laufs die Aufrufkonvention (Probelauf --streng, {@link RiscvMaschine#runMitKonvention}) und
 * meldet jeden Verstoss als FEHLER mit Zeile. Aufruf = jal/jalr mit rd = ra (also auch call), Ruecksprung =
 * jalr zero, 0(ra) (ret); tail wird richtig behandelt. Jede Stelle wird nur einmal gemeldet. Register werden nicht
 * veraendert: Die Werte am Ende sind dieselben wie ohne Pruefung.
 */
final class Aufrufkonvention {

    /** Muss eine Funktion erhalten: sp, s0-s11. */
    private static final int[] ERHALTEN = {2, 8, 9, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27};
    /** t0-t6: Inhalt ist beim Eintritt in eine Funktion beliebig. */
    private static final int[] TEMPORAER = {5, 6, 7, 28, 29, 30, 31};

    /** Offener Aufruf: Ruecksprungadresse, Zeile des Aufrufs, Name der Funktion, sp/s0-s11 beim Aufruf. */
    private record Aufruf(int rueck, int zeile, String name, int[] werte) {
    }

    private final Programm p;
    /** Register der Maschine (dasselbe Feld, nur gelesen). */
    private final int[] x;
    private final List<Meldung> meldungen;

    private final ArrayDeque<Aufruf> offen = new ArrayDeque<>();
    private int aufrufe;
    private int verstoesse;
    /** Pro Register: warum der Wert gerade nicht verwendet werden darf (null = in Ordnung). */
    private final String[] ungueltig = new String[32];
    /** Schon gemeldete Verstoesse (Zeile + Art), damit eine Schleife nicht dieselbe Meldung wiederholt. */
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

    /** Das Register wurde neu gesetzt: sein Wert gilt wieder. */
    void geschrieben(int rd) {
        ungueltig[rd] = null;
    }

    /** Vor dem Ausfuehren: Liest der Befehl ein Register, dessen Inhalt nach der Aufrufkonvention nicht gilt? */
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

    /** jal/jalr mit rd = ra: merkt sp/s0-s11; t0-t6 des Aufrufers gelten in der Funktion nicht. */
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

    /** jalr zero, 0(ra): Ziel hinter dem Aufruf? sp/s0-s11 wie beim Aufruf? Danach gelten t0-t6, a1-a7 nicht mehr. */
    void ruecksprung(Befehl i, int ziel) {
        Aufruf a = offen.peek();
        if (a == null) {
            return; // Ruecksprung aus dem Hauptprogramm: nichts zu vergleichen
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
            ungueltig[r] = null; // nur die erste Verwendung melden
            melde(i.zeile(), RiscvParser.ABI[r], RiscvParser.ABI[r] + " wird gelesen, " + text);
        }
    }

    private void melde(int zeile, String art, String text) {
        if (gemeldet.add(zeile + ":" + art)) {
            verstoesse++;
            meldungen.add(Meldung.fehler(zeile, "Aufrufkonvention: " + text));
        }
    }

    /** Erste Marke mit dieser Adresse, sonst die Adresse selbst. */
    private String markeAn(int adresse) {
        for (Map.Entry<String, Integer> e : p.marken().entrySet()) {
            if (e.getValue() == adresse) {
                return e.getKey();
            }
        }
        return String.format("0x%08X", adresse);
    }
}
