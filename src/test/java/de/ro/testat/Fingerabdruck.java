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
 * Fingerprint of the whole output: SHA-256 per template (60 seeds), exercise type (40 seeds), custom chain,
 * Probelauf example and catalogue, compared by {@link FingerabdruckTest}.
 *
 * After an intentional change run this class with --schreiben and commit the new file. Otherwise a
 * difference is a bug: the same seed would give students a different sheet. The command line (.werk, zip,
 * CSV) is not covered.
 */
public final class Fingerabdruck {

    /** File with the expected values (relative to the project folder). */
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

    /** Name ("vorlage kodierung", "probelauf c-main.c" ...) -&gt; checksum, in fixed order. */
    static Map<String, String> berechne() throws Exception {
        // without the LaTeX resources erzeugen() only returns {"ok":false,...}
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
                pl.append(ok(WebApi.ausfuehren(q, sprache, "", "1"))).append('\n'); // strict mode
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

    /** Counterpart of {@link #text}: lines "name = value"; # and empty lines are ignored. */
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

    /** Fixed, well-mixed seeds (0, 1, 2 ... give almost the same first random numbers). */
    private static String seed(long i, String s) {
        long x = (i + 1) * 0x9E3779B97F4A7C15L ^ s.hashCode() * 0xBF58476D1CE4E5B9L;
        return Long.toHexString(x);
    }

    /** Otherwise an error (ok:false) would be hashed silently and every comparison would pass. */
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
