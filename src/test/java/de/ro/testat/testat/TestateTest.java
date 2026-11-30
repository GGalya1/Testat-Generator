package de.ro.testat.testat;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Exercises;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Karten der Webseite (Testate.ALLE) passen zu den Vorlagen und decken alle Aufgabentypen ab. */
class TestateTest {

    @Test
    void karteUndVorlagePassenZusammen() {
        for (Testate.Karte k : Testate.ALLE) {
            Testat t = Templates.get(k.vorlage()).orElseThrow(() -> new AssertionError("Vorlage fehlt: " + k.vorlage()));
            List<Exercise> ex = t.exercises();
            assertEquals(ex.size(), k.aufgaben().size(), "Testat " + k.nr() + ": je Aufgabe der Vorlage '"
                    + k.vorlage() + "' ein Text auf der Karte (Testate.java)");
            for (Exercise e : ex) {
                assertTrue(k.typen().contains(e.id()), "Testat " + k.nr() + ": Typ " + e.id() + " der Vorlage fehlt in typen");
            }
        }
    }

    @Test
    void jederAufgabentypGehoertZuGenauEinemTestat() {
        List<String> alle = new ArrayList<>();
        Testate.ALLE.forEach(k -> alle.addAll(k.typen()));
        for (String id : Exercises.ids()) {
            assertEquals(1, alle.stream().filter(id::equals).count(),
                    "Aufgabentyp " + id + " muss in genau einer Karte unter typen stehen (Testate.java)");
        }
        assertTrue(Exercises.ids().containsAll(alle), "Unbekannter Typ in Testate.java: " + alle);
    }
}
