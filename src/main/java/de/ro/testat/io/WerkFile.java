package de.ro.testat.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Eingabedatei eines Tutors / einer Tutorin.
 *
 * <pre>
 *   # Kommentare und Leerzeilen werden ignoriert
 *   mein-geheimer-schluessel-fuer-testat-3     &lt;- optional, erste Zeile
 *   123456
 *   234567
 * </pre>
 *
 * Ist die erste (relevante) Zeile eine gueltige Matrikelnummer, gibt es keinen
 * Schluessel. Hinter einer Matrikelnummer darf ein Kommentar stehen ({@code 1234567  # Name}).
 * Ein Schluessel bleibt dagegen genau so, wie er dasteht (auch mit #), damit sich alte Seeds
 * nicht aendern. Ein Schluessel muss mindestens ein Zeichen enthalten, das keine
 * Ziffer ist - so wird eine vertippte Matrikelnummer nie als Schluessel gelesen.
 */
public record WerkFile(Optional<String> key, List<String> matrikel, List<String> warnings) {

    /** Format der Matrikelnummer: 6 oder 7 Ziffern (die TU Darmstadt vergibt 7-stellige Nummern). */
    public static final Pattern MATRIKEL = Pattern.compile("\\d{6,7}");
    private static final Pattern ONLY_DIGITS = Pattern.compile("\\d+");
    /** Matrikelnummer mit Kommentar dahinter, z. B. "1234567  # Erika Mustermann". */
    private static final Pattern MATRIKEL_MIT_KOMMENTAR = Pattern.compile("(\\d{6,7})\\s+#.*");

    /**
     * Liest UTF-8; ist die Datei kein gueltiges UTF-8 (alter Windows-Editor, "ANSI", z. B. ein Umlaut im Kommentar),
     * dann als ISO-8859-1 wie im Probelauf. Frueher brach das Programm dann mit MalformedInputException ab.
     */
    public static WerkFile read(Path path) throws IOException {
        try {
            return parse(Files.readAllLines(path, StandardCharsets.UTF_8));
        } catch (java.nio.charset.MalformedInputException e) {
            WerkFile wf = parse(Files.readAllLines(path, StandardCharsets.ISO_8859_1));
            List<String> warnungen = new ArrayList<>(wf.warnings());
            warnungen.add(0, "Datei ist nicht in UTF-8 gespeichert, sie wird als ISO-8859-1 (ANSI) gelesen."
                    + (wf.key().isPresent() ? " Enthaelt der Schluessel Umlaute, die Datei besser als UTF-8 speichern." : ""));
            return new WerkFile(wf.key(), wf.matrikel(), List.copyOf(warnungen));
        }
    }

    public static WerkFile parse(List<String> lines) {
        Optional<String> key = Optional.empty();
        Set<String> nums = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();
        boolean first = true;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).replace("﻿", "").trim(); // BOM entfernen (Windows-Editoren)
            int lineNo = i + 1;
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            boolean isFirst = first;
            first = false;
            Matcher mitKommentar = MATRIKEL_MIT_KOMMENTAR.matcher(line);
            if (mitKommentar.matches()) {
                line = mitKommentar.group(1);
            }

            if (MATRIKEL.matcher(line).matches()) {
                if (!nums.add(line)) {
                    warnings.add("Zeile " + lineNo + ": Matrikelnummer " + line + " doppelt, wird nur einmal erzeugt.");
                }
            } else if (isFirst && !ONLY_DIGITS.matcher(line).matches()) {
                key = Optional.of(line);
                if (line.length() < 12) {
                    warnings.add("Zeile " + lineNo + ": Schluessel ist kurz (" + line.length()
                            + " Zeichen). Empfohlen sind mindestens 12 zufaellige Zeichen.");
                }
            } else {
                warnings.add("Zeile " + lineNo + ": \"" + line + "\" ist keine gueltige Matrikelnummer "
                        + "(erwartet: " + MATRIKEL.pattern() + "), wird ignoriert.");
            }
        }
        return new WerkFile(key, List.copyOf(nums), List.copyOf(warnings));
    }
}
