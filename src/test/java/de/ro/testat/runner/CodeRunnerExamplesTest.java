package de.ro.testat.runner;

import de.ro.testat.web.WebApi;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each example in src/test/resources/runner states its expected result at the end:
 *
 * <pre>
 *   # ERWARTET: a0 x10 = 55 (0x00000037)        (assembly: #, C: //)
 *   // ERWARTET-CLI: Rückgabewert: 0            (command line only, recursion limit 2000 instead of 500)
 *   # ERWARTET-STRENG: FEHLER in Zeile 7         (assembly with --streng)
 * </pre>
 *
 * The text must appear in the report (whitespace collapsed). New example: work out the result by hand.
 */
class CodeRunnerExamplesTest {

    private static final Pattern ERWARTET = Pattern.compile("(?:#|//)\\s*ERWARTET(-CLI|-STRENG)?:\\s*(.*?)\\s*$");

    @Test
    void jedesBeispielLiefertDasErwarteteErgebnis() throws Exception {
        LargeStack.aktivieren(); // ERWARTET-CLI with recursion depth 2000 as on the command line
        List<String> fehler = new ArrayList<>();
        List<Path> dateien;
        try (Stream<Path> s = Files.list(Path.of(getClass().getResource("/runner").toURI()))) {
            dateien = s.sorted().toList();
        }
        for (Path p : dateien) {
            String q = Files.readString(p, StandardCharsets.UTF_8);
            boolean asm = CodeRunner.erkenneAmInhalt(q) == CodeRunner.Language.ASM;
            int anzahl = 0;
            for (String zeile : q.replace("\r", "").split("\n")) {
                Matcher m = ERWARTET.matcher(zeile);
                if (!m.find() || zeile.trim().indexOf("ERWARTET") > 3) {
                    continue;
                }
                String art = m.group(1) == null ? "" : m.group(1);
                anzahl += art.isEmpty() ? 1 : 0;
                String bericht = switch (art) {
                    case "-CLI" -> asm ? CodeRunner.assembler(q, CodeRunner.MAX_SCHRITTE_ASM, 0).text()
                            : CodeRunner.c(q, CodeRunner.MAX_SCHRITTE_C).text();
                    case "-STRENG" -> CodeRunner.assembler(q, CodeRunner.MAX_SCHRITTE_ASM, 0, true).text();
                    default -> asm ? CodeRunner.assembler(q, CodeRunner.MAX_SCHRITTE_ASM, 0, false).text() // like the website
                            : CodeRunner.c(q, CodeRunner.MAX_SCHRITTE_C, WebApi.MAX_TIEFE_WEB).text();
                };
                if (!norm(bericht).contains(norm(m.group(2)))) {
                    fehler.add(p.getFileName() + ": ERWARTET" + art + " '" + m.group(2) + "' fehlt im Bericht:\n" + bericht);
                }
            }
            if (anzahl == 0) {
                fehler.add(p.getFileName() + ": keine Zeile 'ERWARTET: ...' - bitte das erwartete Ergebnis eintragen");
            }
        }
        assertTrue(fehler.isEmpty(), String.join("\n\n", fehler));
    }

    private static String norm(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }
}
