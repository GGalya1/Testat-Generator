package de.ro.testat.web;

import de.ro.testat.sheet.Templates;

import java.util.List;

/**
 * The four Testate as cards on the website ("Ganzes Testat"); reach the page via WebApi.katalog().
 * TestatCardsTest checks that cards and templates match.
 */
public final class TestatCards {

    private TestatCards() {
    }

    /**
     * @param nr       number of the Testat
     * @param vorlage  template from {@link Templates} for the whole Testat (its title is the card title)
     * @param aufgaben text per exercise on the card, in template order (same count)
     * @param typen    exercise types for "Eigene Auswahl" (also ones not in the template); each type
     *                 belongs to exactly one Testat
     */
    public record Card(int nr, String vorlage, List<String> aufgaben, List<String> typen) {

        public String titel() {
            return Templates.get(vorlage).orElseThrow().title();
        }
    }

    public static final List<Card> ALLE = List.of(
            new Card(1, "grundlagen",
                    List.of("Assembler → Maschinencode", "Maschinencode → Assembler", "C → RISC-V", "RISC-V → C"),
                    List.of("asm2bin", "bin2asm", "c2asm", "asm2c")),
            new Card(2, "funktionen",
                    List.of("Rekursive Funktion in RISC-V", "Funktionsaufruf", "Stackinhalt", "Schleife über ein Array"),
                    List.of("rekursion", "aufruf", "stack", "array", "shift")),
            new Card(3, "prozessor-neu",
                    List.of("Ein-Takt-Prozessor: Timing", "Mehrtakt-Steuerwerk: neuer Befehl", "Pipeline-Hazards"),
                    List.of("eintakt", "mehrtakt", "mehrtakt-neu", "hazards")),
            new Card(4, "speicherhierarchie",
                    List.of("Cache-Parameter", "Zugriffsfolge im Cache", "Miss-Rate eines Programms",
                            "Mittlere Zugriffszeit (AMAT)", "Virtueller Speicher"),
                    List.of("cache-bits", "cache-sim", "cache-prog", "amat", "schreiben", "vm")));
}
