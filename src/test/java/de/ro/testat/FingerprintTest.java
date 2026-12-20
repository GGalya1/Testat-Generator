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
 * Same seed = same sheet (golden master). Regenerate with "Fingerprint --write".
 *
 * <p>Sources: [Feathers04, ch. 13], [FIPS180-4]. See SOURCES.md.
 */
class FingerprintTest {

    @Test
    void ausgabeUnveraendert() throws Exception {
        Map<String, String> soll = Fingerprint.lies(Files.readString(Fingerprint.DATEI, StandardCharsets.UTF_8));
        Map<String, String> ist = Fingerprint.berechne();
        Set<String> alle = new TreeSet<>(soll.keySet());
        alle.addAll(ist.keySet());
        List<String> anders = new ArrayList<>();
        for (String k : alle) {
            String s = soll.get(k);
            String i = ist.get(k);
            if (s == null) {
                anders.add(k + ": neu (noch nicht in fingerprints.txt)");
            } else if (i == null) {
                anders.add(k + ": gibt es nicht mehr");
            } else if (!s.equals(i)) {
                anders.add(k + ": Ausgabe hat sich geaendert");
            }
        }
        assertTrue(anders.isEmpty(), "Ausgabe weicht von src/test/resources/fingerprints.txt ab:\n  "
                + String.join("\n  ", anders)
                + "\nAbsichtlich? Dann 'Fingerprint --write' starten und die Datei mit committen."
                + "\nSonst: Mit demselben Seed entstuende ein anderes Blatt - das darf nicht passieren.");
    }
}
