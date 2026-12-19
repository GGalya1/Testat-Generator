package de.ro.testat;

import de.ro.testat.testat.Templates;
import de.ro.testat.testat.Testat;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {

    @Test
    void seedKontextVorlageIstIhreId() {
        Testat t = Templates.get("funktionen").orElseThrow();
        assertEquals("funktionen", Main.seedKontext(Map.of("vorlage", "funktionen"), t));
    }

    /** Two different custom tests must not share the seed context. */
    @Test
    void seedKontextEigeneTestateVerschieden() {
        Testat t = Templates.get("funktionen").orElseThrow();
        String probe = Main.seedKontext(Map.of("aufgaben", "cache-sim vm", "titel", "Probetestat"), t);
        String echt = Main.seedKontext(Map.of("aufgaben", "cache-sim vm", "titel", "Testat 4"), t);
        String andereListe = Main.seedKontext(Map.of("aufgaben", "cache-sim amat", "titel", "Testat 4"), t);
        assertNotEquals(probe, echt);
        assertNotEquals(echt, andereListe);
        // spaces in the list do not matter
        assertEquals(echt, Main.seedKontext(Map.of("aufgaben", " cache-sim   vm ", "titel", "Testat 4"), t));
    }

    @Test
    void seedAusDerZuordnungsdatei() {
        assertEquals(0x7a2b3c4d5e6f7081L, Main.hexSeed("7a2b3c4d5e6f7081"));
        assertEquals(0x1a2bL, Main.hexSeed(" 0x1A2B "));
        IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> Main.hexSeed("12g4"));
        org.junit.jupiter.api.Assertions.assertTrue(e.getMessage().contains("Hexzahl"), e.getMessage());
    }
    /** A typo in an option must be an error, not the default template. */
    @Test
    void unbekannteOptionIstEinFehler() {
        IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> Main.run(new String[]{"x.werk", "--vorlag", "spruenge"}));
        assertTrue(e.getMessage().contains("--vorlag"), e.getMessage());
    }
}
