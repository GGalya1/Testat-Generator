package de.ro.testat.exercise;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Parses the parameter of an exercise ("typ:parameter" in --aufgaben): empty = "zufall", otherwise
 * a list of forms from a catalogue or exactly one variant. Error messages list the allowed values.
 * Names may be typed with umlauts or as ASCII ("zählen" = "zaehlen"); messages show umlauts.
 */
public final class Selection {

    private Selection() {
    }

    /** null or empty -&gt; "zufall", otherwise trimmed. */
    public static String normal(String auswahl) {
        return auswahl == null || auswahl.isBlank() ? "zufall" : auswahl.trim();
    }

    /**
     * Comma-separated catalogue elements ("zufall" = all, in catalogue order). Case-insensitive,
     * '-' = '_'; praefix allows abbreviations (first match).
     */
    public static <T> List<T> liste(String auswahl, List<T> katalog, Function<T, String> name, boolean praefix, String aufgabe) {
        String a = normal(auswahl);
        if (a.equalsIgnoreCase("zufall")) {
            return List.copyOf(katalog);
        }
        List<T> out = new ArrayList<>();
        for (String teil : a.split(",")) {
            String n = schluessel(teil);
            if (n.isEmpty()) {
                continue; // skip empty parts ("B,,J", ",B"); they would match the first element as a prefix
            }
            T treffer = katalog.stream().filter(x -> schluessel(name.apply(x)).equals(n)).findFirst()
                    .or(() -> praefix ? katalog.stream().filter(x -> schluessel(name.apply(x)).startsWith(n)).findFirst()
                            : java.util.Optional.empty())
                    .orElseThrow(() -> new IllegalArgumentException("Unbekannte Auswahl für " + aufgabe + ": " + teil.trim()
                            + " (erlaubt: " + katalog.stream().map(x -> anzeige(name.apply(x)))
                            .collect(Collectors.joining(", ")) + " oder zufall)"));
            out.add(treffer);
        }
        if (out.isEmpty()) {
            // e.g. only ","
            throw new IllegalArgumentException("Keine Auswahl für " + aufgabe + " (erlaubt: " + katalog.stream()
                    .map(x -> anzeige(name.apply(x))).collect(Collectors.joining(", ")) + " oder zufall)");
        }
        return List.copyOf(out);
    }

    /** Like {@link #liste} for all values of an enum. */
    public static <E extends Enum<E>> List<E> formen(String auswahl, Class<E> typ, boolean praefix, String aufgabe) {
        return liste(auswahl, Arrays.asList(typ.getEnumConstants()), Enum::name, praefix, aufgabe);
    }

    /** Exactly one of the allowed variants or "zufall" (returned in lower case, as ASCII). */
    public static String variante(String auswahl, String aufgabe, String... erlaubt) {
        String a = ascii(normal(auswahl).toLowerCase(Locale.ROOT));
        if (a.equals("zufall") || Arrays.asList(erlaubt).contains(a)) {
            return a;
        }
        throw new IllegalArgumentException(aufgabe + ": Parameter "
                + Arrays.stream(erlaubt).map(Selection::anzeige).collect(Collectors.joining(", ")) + " oder zufall");
    }

    private static String schluessel(String s) {
        return ascii(s.trim().toLowerCase(Locale.ROOT)).replace('-', '_');
    }

    /** Lower-case text with umlauts -&gt; spelling of the names in the code ("größer" -&gt; "groesser"). */
    private static String ascii(String s) {
        return s.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
    }

    /** Name from the code as students see it: SUMME_GROESSER -&gt; "summe_größer". */
    public static String anzeige(String name) {
        return name.toLowerCase(Locale.ROOT).replace("groesse", "größe")
                .replace("ae", "ä").replace("oe", "ö").replace("ue", "ü");
    }
}
