package de.ro.testat.web;

import de.ro.testat.exercise.Exercises;
import de.ro.testat.exercise.cpu.FsmBefehl;
import de.ro.testat.exercise.cpu.FsmKatalog;
import de.ro.testat.exercise.cpu.FsmSignale;
import de.ro.testat.exercise.cpu.FsmSuche;
import de.ro.testat.latex.DocumentBuilder;
import de.ro.testat.testat.Templates;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Writes JVM reference outputs of the WebApi (one JSON line per case); web/test/smoke.mjs compares the
 * TeaVM JavaScript with them character by character. Runs only with -Pweb.
 *
 * <p>Sources: [McKeeman98], [YCER11]. See QUELLEN.md.
 */
class WebReferenzTest {

    static final int SEEDS_JE_VORLAGE = 10;
    static final int SEEDS_JE_TYP = 5;

    /** Example programs for the Probelauf (correct, with syntax and runtime errors). */
    static final String PROBELAUF = "/probelauf";

    @Test
    void referenzSchreiben() throws IOException {
        String ziel = System.getProperty("web.referenz");
        assumeTrue(ziel != null && !ziel.isBlank(), "nur mit -Pweb");
        for (String r : DocumentBuilder.resourceNames()) {
            try (InputStream in = WebReferenzTest.class.getResourceAsStream("/latex/" + r)) {
                WebApi.setzeRessource(r, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        Path pfad = Path.of(ziel);
        Files.createDirectories(pfad.toAbsolutePath().getParent());
        int faelle = 0;
        try (Writer w = Files.newBufferedWriter(pfad, StandardCharsets.UTF_8)) {
            for (String id : Templates.all().keySet()) {
                for (int i = 0; i < SEEDS_JE_VORLAGE; i++) {
                    faelle += fall(w, id, "", seed(i, id));
                }
            }
            for (String typ : Exercises.ids()) {
                for (int i = 0; i < SEEDS_JE_TYP; i++) {
                    faelle += fall(w, "", typ, seed(i, typ));
                }
            }
            faelle += automat(w);
            for (Path datei : probelaufDateien()) {
                String quelle = Files.readString(datei, StandardCharsets.UTF_8);
                String name = datei.getFileName().toString();
                faelle += probelauf(w, name, quelle, "", "", "");
                if (name.endsWith(".s")) {
                    faelle += probelauf(w, name, quelle, "", "1", "");
                    faelle += probelauf(w, name, quelle, "", "", "1");     // strict mode
                    faelle += probelauf(w, name, quelle, "c", "", "");     // assembly as C: syntax error
                } else {
                    faelle += probelauf(w, name, quelle, "c", "", "");
                }
            }
        }
        assertTrue(faelle > 0);
    }

    static List<Path> probelaufDateien() throws IOException {
        try (Stream<Path> s = Files.list(Path.of(WebReferenzTest.class.getResource(PROBELAUF).toURI()))) {
            return s.sorted().toList();
        } catch (java.net.URISyntaxException e) {
            throw new IOException(e);
        }
    }

    /** Automat ueben: catalogue, one solution per instruction and changed/wrong inputs (fixed randomness). */
    private static int automat(Writer w) throws IOException {
        int faelle = 0;
        w.write("{\"fsm\":\"katalog\",\"ausgabe\":" + WebApi.json(WebApi.fsmKatalog()) + "}\n");
        faelle++;
        Random r = new Random(20261128);
        List<String> vorschlaege = FsmSignale.vorschlaege();
        List<FsmBefehl> befehle = new ArrayList<>(FsmKatalog.befehle());
        // custom instructions: all combinations for fsmBefehl (also rejected ones), every fourth valid one checked
        int gueltig = 0;
        for (FsmKatalog.Baustein rd : FsmKatalog.rdBausteine()) {
            for (FsmKatalog.Baustein pc : FsmKatalog.pcBausteine()) {
                for (FsmKatalog.Baustein m : FsmKatalog.memBausteine()) {
                    String id = "eigen:" + rd.id() + "," + pc.id() + "," + m.id();
                    String aus = WebApi.fsmBefehl(id);
                    w.write("{\"fsm\":\"befehl\",\"befehl\":" + WebApi.json(id) + ",\"ausgabe\":" + WebApi.json(aus) + "}\n");
                    faelle++;
                    if (aus.startsWith("{\"ok\":true") && gueltig++ % 4 == 0) {
                        befehle.add(FsmKatalog.befehlOderFehler(id));
                    }
                }
            }
        }
        w.write("{\"fsm\":\"befehl\",\"befehl\":\"lw\",\"ausgabe\":" + WebApi.json(WebApi.fsmBefehl("lw")) + "}\n");
        faelle++;
        for (FsmBefehl b : befehle) {
            List<List<String>> loesung = FsmSuche.eineLoesung(b);
            for (int v = 0; v < 6; v++) {
                StringBuilder eingabe = new StringBuilder();
                // number of states: v = 1 one fewer (if possible), v = 2 one empty extra
                int anzahl = v == 1 && loesung.size() > 1 ? loesung.size() - 1 : v == 2 ? loesung.size() + 1 : loesung.size();
                for (int z = 0; z < anzahl; z++) {
                    List<String> felder = new ArrayList<>(z < loesung.size() ? loesung.get(z) : List.of());
                    if (v > 2 && r.nextInt(2) == 0 && !felder.isEmpty()) {
                        felder.remove(r.nextInt(felder.size()));
                    }
                    if (v > 2 && r.nextInt(2) == 0) {
                        felder.add(vorschlaege.get(r.nextInt(vorschlaege.size())));
                    }
                    if (v == 5 && z == 0) {
                        felder.add("ALUSrc = 11"); // input error
                    }
                    while (felder.size() > FsmSignale.FELDER) {
                        felder.remove(0);
                    }
                    eingabe.append(z > 0 ? "\n" : "").append(String.join("\t", felder));
                }
                String aus = WebApi.fsmPruefen(b.id(), eingabe.toString());
                assertTrue(aus.startsWith("{\"ok\":true"), b.id() + ": " + aus);
                w.write("{\"fsm\":\"pruefen\",\"befehl\":" + WebApi.json(b.id()) + ",\"eingabe\":"
                        + WebApi.json(eingabe.toString()) + ",\"ausgabe\":" + WebApi.json(aus) + "}\n");
                faelle++;
            }
        }
        return faelle;
    }

    private static int probelauf(Writer w, String name, String quelle, String sprache, String schritte, String streng)
            throws IOException {
        String aus = WebApi.ausfuehren(quelle, sprache, schritte, streng);
        assertTrue(aus.startsWith("{\"ok\":true"), name + ": " + aus);
        w.write("{\"probelauf\":" + WebApi.json(name) + ",\"quelle\":" + WebApi.json(quelle)
                + ",\"sprache\":" + WebApi.json(sprache) + ",\"schritte\":" + WebApi.json(schritte)
                + ",\"streng\":" + WebApi.json(streng)
                + ",\"ausgabe\":" + WebApi.json(aus) + "}\n");
        return 1;
    }

    private static String seed(int i, String text) {
        return WebApi.hex16((i + 1) * 0x9E3779B97F4A7C15L ^ text.hashCode());
    }

    private static int fall(Writer w, String vorlage, String kette, String seed) throws IOException {
        String aus = WebApi.erzeugen(vorlage, kette, "", seed);
        assertTrue(aus.startsWith("{\"ok\":true"), vorlage + kette + " " + seed + ": " + aus);
        w.write("{\"vorlage\":" + WebApi.json(vorlage) + ",\"kette\":" + WebApi.json(kette)
                + ",\"seed\":" + WebApi.json(seed) + ",\"ausgabe\":" + WebApi.json(aus) + "}\n");
        return 1;
    }
}
