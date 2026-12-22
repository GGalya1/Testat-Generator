package de.ro.testat.exercise;

import de.ro.testat.sheet.Exercises;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SelectionTest {

    enum Color { ROT, GRUEN_HELL, GRUEN, BLAU }

    @Test
    void leerUndZufallLiefernAlles() {
        assertEquals(List.of(Color.values()), Selection.formen(null, Color.class, false, "test"));
        assertEquals(List.of(Color.values()), Selection.formen("  ", Color.class, false, "test"));
        assertEquals(List.of(Color.values()), Selection.formen("ZUFALL", Color.class, false, "test"));
    }

    @Test
    void listeMitBindestrichUndGrossschreibung() {
        assertEquals(List.of(Color.BLAU, Color.GRUEN_HELL), Selection.formen("Blau, gruen-hell", Color.class, false, "test"));
    }

    /** An exact name wins over a prefix (gruen is also a prefix of gruen_hell). */
    @Test
    void praefixNurWennKeinExakterTreffer() {
        assertEquals(List.of(Color.GRUEN), Selection.formen("gruen", Color.class, true, "test"));
        assertEquals(List.of(Color.BLAU), Selection.formen("bl", Color.class, true, "test"));
        assertThrows(IllegalArgumentException.class, () -> Selection.formen("bl", Color.class, false, "test"));
    }

    @Test
    void fehlermeldungNenntErlaubteWerte() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Selection.formen("lila", Color.class, false, "test"));
        assertTrue(e.getMessage().contains("rot, grün_hell, grün, blau"), e.getMessage());
    }

    /** The website shows the names with umlauts, so they can be typed like that; ASCII still works. */
    @Test
    void umlauteUndAscii() {
        assertEquals(List.of(Color.GRUEN), Selection.formen("Grün", Color.class, false, "test"));
        assertEquals("rueckwaerts", Selection.variante("Rückwärts", "t", "vorwaerts", "rueckwaerts"));
        assertEquals("summe_größer", Selection.anzeige("SUMME_GROESSER"));
        for (String s : List.of("cache-bits:vorwärts", "cache-bits:rückwärts", "cache-bits:rueckwaerts", "aufruf:zählen",
                "aufruf:zaehlen", "array:summe_größer,zählen,präfixsumme", "array:summe_groesser,zaehlen,praefixsumme")) {
            assertEquals(1, Exercises.parseChain(s).size(), s);
        }
    }

    @Test
    void variante() {
        assertEquals("zufall", Selection.variante(null, "t", "a", "b"));
        assertEquals("b", Selection.variante(" B ", "t", "a", "b"));
        assertThrows(IllegalArgumentException.class, () -> Selection.variante("c", "t", "a", "b"));
    }
    /** Empty parts ("B,,J", ",B") are skipped; only commas is an error listing the allowed values. */
    @Test
    void leereTeileUndNurKommas() {
        assertEquals(List.of(Color.BLAU), Selection.formen(",blau,", Color.class, true, "test"));
        assertEquals(List.of(Color.ROT, Color.BLAU), Selection.formen("rot,,blau", Color.class, true, "test"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Selection.formen(",", Color.class, false, "test"));
        assertTrue(e.getMessage().contains("rot, grün_hell, grün, blau"), e.getMessage());
        // via the catalogue
        assertThrows(IllegalArgumentException.class, () -> Exercises.create("mehrtakt-neu", ","));
    }
}
