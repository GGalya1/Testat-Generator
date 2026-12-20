package de.ro.testat.web;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.sheet.Exercises;
import de.ro.testat.sheet.Templates;
import de.ro.testat.sheet.Testat;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Website cards (TestatCards.ALLE) match the templates and cover all exercise types. */
class TestatCardsTest {

    @Test
    void karteUndVorlagePassenZusammen() {
        for (TestatCards.Card k : TestatCards.ALLE) {
            Testat t = Templates.get(k.vorlage()).orElseThrow(() -> new AssertionError("Vorlage fehlt: " + k.vorlage()));
            List<Exercise> ex = t.exercises();
            assertEquals(ex.size(), k.aufgaben().size(), "Testat " + k.nr() + ": je Aufgabe der Vorlage '"
                    + k.vorlage() + "' ein Text auf der Karte (TestatCards.java)");
            for (Exercise e : ex) {
                assertTrue(k.typen().contains(e.id()), "Testat " + k.nr() + ": Typ " + e.id() + " der Vorlage fehlt in typen");
            }
        }
    }

    @Test
    void jederAufgabentypGehoertZuGenauEinemTestat() {
        List<String> alle = new ArrayList<>();
        TestatCards.ALLE.forEach(k -> alle.addAll(k.typen()));
        for (String id : Exercises.ids()) {
            assertEquals(1, alle.stream().filter(id::equals).count(),
                    "Aufgabentyp " + id + " muss in genau einer Karte unter typen stehen (TestatCards.java)");
        }
        assertTrue(Exercises.ids().containsAll(alle), "Unbekannter Typ in TestatCards.java: " + alle);
    }
}
