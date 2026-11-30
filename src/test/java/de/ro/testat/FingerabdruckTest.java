package de.ro.testat;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Gleicher Seed = gleiches Blatt: vergleicht die Ausgabe aller Vorlagen, Aufgabentypen, Probelauf-Beispiele
 * und des Katalogs mit src/test/resources/fingerabdruck.txt. Bei einer absichtlichen Aenderung die Datei
 * mit "Fingerabdruck --schreiben" neu erzeugen (siehe {@link Fingerabdruck}).
 */
class FingerabdruckTest {

    @Test
    void ausgabeUnveraendert() throws Exception {
        Map<String, String> soll = Fingerabdruck.lies(Files.readString(Fingerabdruck.DATEI, StandardCharsets.UTF_8));
        Map<String, String> ist = Fingerabdruck.berechne();
        Set<String> alle = new TreeSet<>(soll.keySet());
        alle.addAll(ist.keySet());
        List<String> anders = new ArrayList<>();
        for (String k : alle) {
            String s = soll.get(k);
            String i = ist.get(k);
            if (s == null) {
                anders.add(k + ": neu (noch nicht in fingerabdruck.txt)");
            } else if (i == null) {
                anders.add(k + ": gibt es nicht mehr");
            } else if (!s.equals(i)) {
                anders.add(k + ": Ausgabe hat sich geaendert");
            }
        }
        assertTrue(anders.isEmpty(), "Ausgabe weicht von src/test/resources/fingerabdruck.txt ab:\n  "
                + String.join("\n  ", anders)
                + "\nAbsichtlich? Dann 'Fingerabdruck --schreiben' starten und die Datei mit committen."
                + "\nSonst: Mit demselben Seed entstuende ein anderes Blatt - das darf nicht passieren.");
    }
}
