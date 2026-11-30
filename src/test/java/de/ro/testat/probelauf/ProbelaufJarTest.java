package de.ro.testat.probelauf;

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
 * Das kleine jar fuer Studierende (testat-generator-probelauf.jar) enthaelt nur, was pom.xml bei
 * "probelauf-jar" unter includes nennt. Braucht der Probelauf eine Klasse aus einem anderen Paket, die dort
 * fehlt, laeuft im jar nichts mehr (so geschehen mit JdkRandom: NoClassDefFoundError bei jedem
 * Assemblerprogramm) - die anderen Tests merken das nicht, sie haben alle Klassen im Klassenpfad.
 */
class ProbelaufJarTest {

    private static final Pattern REFERENZ = Pattern.compile("de\\.ro\\.testat\\.([a-z.]+)\\.([A-Z]\\w*)");

    @Test
    void alleBenutztenKlassenSindImJar() throws Exception {
        String pom = Files.readString(Path.of("pom.xml"), StandardCharsets.UTF_8);
        int start = pom.indexOf("<id>probelauf-jar</id>");
        assertTrue(start > 0, "Ausfuehrung probelauf-jar nicht in pom.xml gefunden");
        String block = pom.substring(start, pom.indexOf("</includes>", start));
        List<String> includes = new ArrayList<>();
        Matcher inc = Pattern.compile("<include>([^<]+)</include>").matcher(block);
        while (inc.find()) {
            includes.add(inc.group(1).trim());
        }

        List<String> fehlend = new ArrayList<>();
        try (Stream<Path> dateien = Files.walk(Path.of("src/main/java/de/ro/testat/probelauf"))) {
            for (Path p : dateien.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher m = REFERENZ.matcher(Files.readString(p, StandardCharsets.UTF_8));
                while (m.find()) {
                    String klasse = "de/ro/testat/" + m.group(1).replace('.', '/') + "/" + m.group(2) + ".class";
                    if (includes.stream().noneMatch(i -> passt(i, klasse))) {
                        fehlend.add(p.getFileName() + ": " + klasse);
                    }
                }
            }
        }
        assertTrue(fehlend.isEmpty(), "Im Probelauf-jar fehlen (pom.xml, includes von probelauf-jar): " + fehlend);
    }

    /** Ant-Muster wie im maven-jar-plugin: ** = beliebige Pfade, * = beliebige Zeichen ohne '/'. */
    private static boolean passt(String muster, String pfad) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < muster.length(); i++) {
            char c = muster.charAt(i);
            if (c == '*' && i + 1 < muster.length() && muster.charAt(i + 1) == '*') {
                regex.append(".*");
                i++;
            } else if (c == '*') {
                regex.append("[^/]*");
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return pfad.matches(regex.toString());
    }
}
