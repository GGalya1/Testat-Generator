package de.ro.testat;

import de.ro.testat.exercise.Exercises;
import de.ro.testat.latex.DocumentBuilder;
import de.ro.testat.testat.Templates;
import de.ro.testat.web.WebApi;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Fingerabdruck der gesamten Ausgabe: SHA-256 je Vorlage, Aufgabentyp, Probelauf-Beispiel und Katalog.
 *
 * <pre>
 *   je Vorlage   60 Seeds    (alle Blaetter Zeichen fuer Zeichen, ueber WebApi.erzeugen)
 *   je Aufgabentyp 40 Seeds
 *   eine eigene Kette mit Parametern, Titel und mehreren Seeds
 *   je Probelauf-Beispiel aus src/test/resources/probelauf: jede Sprache, mit/ohne Schritte, strenger Modus
 *   Katalog
 * </pre>
 *
 * Die erwarteten Werte stehen in src/test/resources/fingerabdruck.txt; {@link FingerabdruckTest} vergleicht
 * bei jedem "mvn test". Weicht etwas ab, hat sich die Ausgabe geaendert: Ist das absichtlich (neues
 * Aufgabenformat, geaenderte Meldung ...), diese Klasse mit dem Argument --schreiben starten (IntelliJ: main,
 * Program arguments), dann wird die Datei neu geschrieben - und die Aenderung ist im Commit zu sehen.
 * Sonst ist es ein Fehler: Studierende bekaemen mit demselben Seed ein anderes Blatt.
 *
 * Die Kommandozeile (.werk, Zip, CSV) deckt das nicht ab; dafuer vorher/nachher je ein Zip erzeugen
 * und die entpackten Dateien vergleichen (Zeitstempel im Namen ignorieren).
 */
public final class Fingerabdruck {

    /** Datei mit den erwarteten Werten (relativ zum Projektordner, wie bei mvn und IntelliJ). */
    static final Path DATEI = Path.of("src/test/resources/fingerabdruck.txt");

    private Fingerabdruck() {
    }

    public static void main(String[] args) throws Exception {
        long t0 = System.nanoTime();
        Map<String, String> werte = berechne();
        if (args.length > 0 && args[0].equals("--schreiben")) {
            Files.writeString(DATEI, text(werte), StandardCharsets.UTF_8);
            System.out.println(werte.size() + " Werte nach " + DATEI.toAbsolutePath() + " geschrieben");
        } else {
            System.out.print(text(werte));
        }
        System.err.println("(" + (System.nanoTime() - t0) / 1_000_000 + " ms)");
    }

    /** Name ("vorlage kodierung", "probelauf c-main.c" ...) -> Pruefsumme, in fester Reihenfolge. */
    static Map<String, String> berechne() throws Exception {
        // ohne die LaTeX-Ressourcen liefert erzeugen() nur {"ok":false,...} - dann waere jeder Abdruck gleich
        for (String r : DocumentBuilder.resourceNames()) {
            try (InputStream in = Fingerabdruck.class.getResourceAsStream("/latex/" + r)) {
                WebApi.setzeRessource(r, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        Map<String, String> werte = new LinkedHashMap<>();
        for (String v : Templates.all().keySet()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 60; i++) {
                sb.append(ok(WebApi.erzeugen(v, "", "", seed(i, v)))).append('\n');
            }
            werte.put("vorlage " + v, sha(sb));
        }
        for (String t : Exercises.ids()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 40; i++) {
                sb.append(ok(WebApi.erzeugen("", t, "", seed(i, t)))).append('\n');
            }
            werte.put("typ " + t, sha(sb));
        }
        werte.put("kette", sha(ok(WebApi.erzeugen("",
                "asm2bin:B,J asm2bin:S bin2asm:R c2asm:schleife rekursion", "Probe", "1,2,3,ff,123456789abcdef"))));
        for (Path p : beispiele()) {
            String q = Files.readString(p, StandardCharsets.UTF_8);
            StringBuilder pl = new StringBuilder();
            for (String sprache : new String[]{"", "asm", "c"}) {
                for (String schritte : new String[]{"", "1"}) {
                    pl.append(ok(WebApi.ausfuehren(q, sprache, schritte, ""))).append('\n');
                }
                pl.append(ok(WebApi.ausfuehren(q, sprache, "", "1"))).append('\n'); // strenger Modus
            }
            werte.put("probelauf " + p.getFileName(), sha(pl));
        }
        werte.put("katalog", sha(WebApi.katalog()));
        return werte;
    }

    static String text(Map<String, String> werte) {
        StringBuilder sb = new StringBuilder("# Erwartete Pruefsummen, erzeugt mit: Fingerabdruck --schreiben (siehe Klasse)\n");
        werte.forEach((k, v) -> sb.append(k).append(" = ").append(v).append('\n'));
        return sb.toString();
    }

    /** Gegenstueck zu {@link #text}: Zeilen "name = wert", # und Leerzeilen werden ignoriert. */
    static Map<String, String> lies(String text) {
        Map<String, String> werte = new LinkedHashMap<>();
        for (String z : text.split("\n")) {
            int i = z.lastIndexOf(" = ");
            if (!z.isBlank() && !z.startsWith("#") && i > 0) {
                werte.put(z.substring(0, i).trim(), z.substring(i + 3).trim());
            }
        }
        return werte;
    }

    /** Feste, gut gemischte Seeds (nicht 0, 1, 2 ...: deren erste Zufallszahlen sind fast gleich). */
    private static String seed(long i, String s) {
        long x = (i + 1) * 0x9E3779B97F4A7C15L ^ s.hashCode() * 0xBF58476D1CE4E5B9L;
        return Long.toHexString(x);
    }

    /** Ein Fehler (ok:false) wuerde sonst still mitgehasht und jeder Vergleich "stimmen". */
    private static String ok(String json) {
        if (!json.startsWith("{\"ok\":true")) {
            throw new IllegalStateException("WebApi meldet einen Fehler: " + json);
        }
        return json;
    }

    private static List<Path> beispiele() throws Exception {
        try (Stream<Path> s = Files.list(Path.of(Fingerabdruck.class.getResource("/probelauf").toURI()))) {
            return s.sorted().toList();
        }
    }

    private static String sha(CharSequence s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(d).substring(0, 16);
    }
}
