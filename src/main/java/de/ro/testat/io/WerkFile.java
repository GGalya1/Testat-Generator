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
 * Input file of a tutor.
 *
 * <pre>
 *   # comments and empty lines are ignored
 *   mein-geheimer-schluessel-fuer-testat-3     &lt;- optional, first line
 *   123456
 *   234567
 * </pre>
 *
 * If the first line is a valid matriculation number there is no key. A key is taken exactly as written
 * (also with #, so old seeds stay the same) and must contain a non-digit, so a mistyped number is never
 * read as a key.
 */
public record WerkFile(Optional<String> key, List<String> matrikel, List<String> warnings) {

    /** Matriculation number: 6 or 7 digits (TU Darmstadt uses 7). */
    public static final Pattern MATRIKEL = Pattern.compile("\\d{6,7}");
    private static final Pattern ONLY_DIGITS = Pattern.compile("\\d+");
    /** Matriculation number with a comment, e.g. "1234567  # Erika Mustermann". */
    private static final Pattern MATRIKEL_MIT_KOMMENTAR = Pattern.compile("(\\d{6,7})\\s+#.*");

    /** Reads UTF-8; falls back to ISO-8859-1 for files from old Windows editors ("ANSI"). */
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
            String line = lines.get(i).replace("﻿", "").trim(); // remove BOM (Windows editors)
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
