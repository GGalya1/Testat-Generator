package de.ro.testat.testat;

import java.util.List;

/**
 * Die vier Testate, wie die Webseite sie als Karten zeigt ("Ganzes Testat"). Frueher stand das als TESTATE
 * in web/app.js und musste bei jeder Aenderung einer Vorlage von Hand nachgezogen werden; jetzt kommt es
 * ueber WebApi.katalog() auf die Seite, und TestateTest prueft, dass Karte und Vorlage zusammenpassen.
 */
public final class Testate {

    private Testate() {
    }

    /**
     * @param nr       Nummer des Testats
     * @param vorlage  Vorlage aus {@link Templates}, die das ganze Testat erzeugt (ihr Titel ist der Kartentitel)
     * @param aufgaben Text je Aufgabe auf der Karte, in der Reihenfolge der Vorlage (gleich viele wie dort)
     * @param typen    Aufgabentypen dieses Testats fuer "Eigene Auswahl" (auch solche, die nicht in der
     *                 Vorlage sind, z. B. mehrtakt-neu); jeder Typ gehoert zu genau einem Testat
     */
    public record Karte(int nr, String vorlage, List<String> aufgaben, List<String> typen) {

        public String titel() {
            return Templates.get(vorlage).orElseThrow().title();
        }
    }

    public static final List<Karte> ALLE = List.of(
            new Karte(1, "grundlagen",
                    List.of("Assembler → Maschinencode", "Maschinencode → Assembler", "C → RISC-V", "RISC-V → C"),
                    List.of("asm2bin", "bin2asm", "c2asm", "asm2c")),
            new Karte(2, "funktionen",
                    List.of("Rekursive Funktion in RISC-V", "Funktionsaufruf", "Stackinhalt", "Schleife über ein Array"),
                    List.of("rekursion", "aufruf", "stack", "array", "shift")),
            new Karte(3, "prozessor",
                    List.of("Eintakt-Prozessor: Timing", "Mehrtakt-Steuerwerk erweitern", "Pipeline-Konflikte"),
                    List.of("eintakt", "mehrtakt", "mehrtakt-neu", "hazards")),
            new Karte(4, "speicherhierarchie",
                    List.of("Cache-Parameter", "Zugriffsfolge im Cache", "Miss-Rate eines Programms",
                            "Mittlere Zugriffszeit (AMAT)", "Virtueller Speicher"),
                    List.of("cache-bits", "cache-sim", "cache-prog", "amat", "schreiben", "vm")));
}
