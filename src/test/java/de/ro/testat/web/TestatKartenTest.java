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

/** Website cards (TestatKarten.ALLE) match the templates and cover all exercise types. */
class TestatKartenTest {

    @Test
    void karteUndVorlagePassenZusammen() {
        for (TestatKarten.Karte k : TestatKarten.ALLE) {
            Testat t = Templates.get(k.vorlage()).orElseThrow(() -> new AssertionError("Vorlage fehlt: " + k.vorlage()));
            List<Exercise> ex = t.exercises();
            assertEquals(ex.size(), k.aufgaben().size(), "Testat " + k.nr() + ": je Aufgabe der Vorlage '"
                    + k.vorlage() + "' ein Text auf der Karte (TestatKarten.java)");
            for (Exercise e : ex) {
                assertTrue(k.typen().contains(e.id()), "Testat " + k.nr() + ": Typ " + e.id() + " der Vorlage fehlt in typen");
            }
        }
    }

    @Test
    void jederAufgabentypGehoertZuGenauEinemTestat() {
        List<String> alle = new ArrayList<>();
        TestatKarten.ALLE.forEach(k -> alle.addAll(k.typen()));
        for (String id : Exercises.ids()) {
            assertEquals(1, alle.stream().filter(id::equals).count(),
                    "Aufgabentyp " + id + " muss in genau einer Karte unter typen stehen (TestatKarten.java)");
        }
        assertTrue(Exercises.ids().containsAll(alle), "Unbekannter Typ in TestatKarten.java: " + alle);
    }
}
