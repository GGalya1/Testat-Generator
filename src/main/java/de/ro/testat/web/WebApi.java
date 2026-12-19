package de.ro.testat.web;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Exercises;
import de.ro.testat.latex.DocumentBuilder;
import de.ro.testat.probelauf.Probelauf;
import de.ro.testat.testat.Templates;
import de.ro.testat.testat.Testate;
import de.ro.testat.testat.Testat;
import org.teavm.jso.JSExport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interface for the website, compiled to JavaScript with TeaVM; runs fully in the browser. Testate for
 * practice only (no keys or .werk files). Only JSON strings cross the Java/JS boundary.
 *
 * <p>Sources: [TeaVM], [TeaVM-Modules]. See QUELLEN.md.
 */
public final class WebApi {

    /** Maximum number of sheets at once. */
    public static final int MAX_BLAETTER = 20;

    /** C recursion limit on the website: no large-stack thread in the browser (CLI: 2000). */
    public static final int MAX_TIEFE_WEB = 500;

    /** Maximum source length for the Probelauf (characters). */
    public static final int MAX_QUELLE = 50_000;

    /** Static LaTeX files (praeambel.tex, ...), passed in by the website. */
    private static final Map<String, String> RESSOURCEN = new HashMap<>();

    private WebApi() {
    }

    /**
     * Everything the website needs for the selection:
     * {@code {"vorlagen":[{"id","titel","aufgaben":[...]}], "typen":[{"id","titel","inhalt","parameter"}], "ressourcen":[...]}}
     */
    @JSExport
    public static String katalog() {
        Json j = new Json().objekt().name("vorlagen").liste();
        for (String id : Templates.all().keySet()) {
            Testat t = Templates.get(id).orElseThrow();
            j.objekt().feld("id", id).feld("titel", t.title()).name("aufgaben").liste();
            for (Exercise e : t.exercises()) {
                j.wert(e.describe());
            }
            j.ende().ende();
        }
        j.ende().name("typen").liste();
        for (Map.Entry<String, Exercises.Info> e : Exercises.infos().entrySet()) {
            Exercises.Info i = e.getValue();
            j.objekt().feld("id", e.getKey()).feld("titel", i.titel()).feld("inhalt", i.inhalt())
                    .feld("parameter", i.parameter()).ende();
        }
        j.ende().name("testate").liste();
        for (Testate.Karte k : Testate.ALLE) {
            j.objekt().feld("nr", k.nr()).feld("titel", k.titel()).feld("vorlage", k.vorlage())
                    .feld("aufgaben", k.aufgaben()).feld("typen", k.typen()).ende();
        }
        return j.ende().feld("ressourcen", DocumentBuilder.resourceNames()).ende().toString();
    }

    /** The website loads praeambel.tex etc. and passes them in once. */
    @JSExport
    public static void setzeRessource(String name, String inhalt) {
        RESSOURCEN.put(name, inhalt);
    }

    /**
     * Generates Testate for practice.
     *
     * @param vorlage template id, or empty, then {@code kette} applies
     * @param kette   custom chain as in --aufgaben, e.g. "asm2bin:B,J bin2asm"
     * @param titel   heading for a custom chain (empty: "Testat zum Üben")
     * @param seeds   seeds as hex, comma-separated; one seed = one sheet
     * @return {@code {"ok":true,"name":...,"beschreibung":...,"blaetter":[{"name","seed","fragen":[...]}],
     *         "dateien":{"main.tex":...}}} or {@code {"ok":false,"fehler":"..."}}
     */
    @JSExport
    public static String erzeugen(String vorlage, String kette, String titel, String seeds) {
        try {
            return erzeugenOderFehler(leer(vorlage), leer(kette), leer(titel), leer(seeds));
        } catch (IllegalArgumentException e) {
            return fehler(e.getMessage());
        } catch (Throwable e) {
            // e.g. IllegalStateException if a solution fails its check
            return fehler("Interner Fehler: " + e);
        }
    }

    /** Like {@link #erzeugen} without catching errors, so the JS stack trace arrives (web/test/smoke.mjs). */
    @JSExport
    public static String erzeugenOhneSchutz(String vorlage, String kette, String titel, String seeds) {
        return erzeugenOderFehler(leer(vorlage), leer(kette), leer(titel), leer(seeds));
    }

    private static String erzeugenOderFehler(String vorlage, String kette, String titel, String seeds) {
        Testat testat;
        String name;
        if (!vorlage.isEmpty()) {
            testat = Templates.get(vorlage).orElseThrow(
                    () -> new IllegalArgumentException("Unbekannte Vorlage: " + vorlage));
            name = "testat_zum_ueben_" + vorlage;
        } else {
            if (kette.isEmpty()) {
                throw new IllegalArgumentException("Bitte mindestens eine Aufgabe auswählen.");
            }
            testat = Testat.builder("eigen", titel.isEmpty() ? "Testat zum Üben" : titel)
                    .addAll(Exercises.parseChain(kette))
                    .build();
            name = "testat_zum_ueben_eigen";
        }

        List<Long> seedListe = new ArrayList<>();
        for (String s : seeds.split(",")) {
            if (!s.trim().isEmpty()) {
                seedListe.add(hexZuLong(s.trim()));
            }
        }
        if (seedListe.isEmpty()) {
            throw new IllegalArgumentException("Kein Seed angegeben.");
        }
        if (seedListe.size() > MAX_BLAETTER) {
            throw new IllegalArgumentException("Höchstens " + MAX_BLAETTER + " Testate auf einmal.");
        }

        List<DocumentBuilder.Entry> entries = new ArrayList<>();
        Json blaetter = new Json().liste();
        for (int b = 0; b < seedListe.size(); b++) {
            long seed = seedListe.get(b);
            String blattName = "Variante-" + (b + 1);
            List<Exercise.Part> parts = testat.generate(seed);
            entries.add(new DocumentBuilder.Entry(blattName, seed, parts));
            blaetter.objekt().feld("name", blattName).feld("seed", hex16(seed)).name("fragen").liste();
            for (Exercise.Part part : parts) {
                blaetter.wert(part.frage());
            }
            blaetter.ende().ende();
        }
        blaetter.ende();

        Map<String, String> dateien = DocumentBuilder.build(testat, name, entries, r -> {
            String inhalt = RESSOURCEN.get(r);
            if (inhalt == null) {
                throw new IllegalStateException("Ressource fehlt: " + r + " (setzeRessource nicht aufgerufen)");
            }
            return inhalt;
        });

        Json j = new Json().objekt().feld("ok", true).feld("name", name).feld("titel", testat.title())
                .feld("beschreibung", testat.describe()).name("blaetter").roh(blaetter.toString())
                .name("dateien").objekt();
        for (Map.Entry<String, String> e : dateien.entrySet()) {
            j.feld(e.getKey(), e.getValue());
        }
        return j.ende().ende().toString();
    }

    // --- Probelauf

    /**
     * Probelauf: runs own code without grading.
     *
     * @param quelle   RISC-V assembly or C
     * @param sprache  "asm", "c" or empty (detect from content)
     * @param schritte "1" = show each executed instruction (like --schritte)
     * @param streng   "1" = check the calling convention (like --streng)
     * @return {@code {"ok":true,"sprache":"asm"|"c","erkannt":bool,"fehler":bool,"text":"..."}}
     *         or {@code {"ok":false,"fehler":"..."}}
     */
    @JSExport
    public static String ausfuehren(String quelle, String sprache, String schritte, String streng) {
        try {
            return ausfuehrenOderFehler(quelle == null ? "" : quelle, leer(sprache), leer(schritte), leer(streng));
        } catch (IllegalArgumentException e) {
            return fehler(e.getMessage());
        } catch (Throwable e) {
            return fehler("Interner Fehler: " + e);
        }
    }

    /** Like {@link #ausfuehren} without catching errors (web/test/smoke.mjs). */
    @JSExport
    public static String ausfuehrenOhneSchutz(String quelle, String sprache, String schritte, String streng) {
        return ausfuehrenOderFehler(quelle == null ? "" : quelle, leer(sprache), leer(schritte), leer(streng));
    }

    private static String ausfuehrenOderFehler(String quelle, String sprache, String schritte, String streng) {
        String q = !quelle.isEmpty() && quelle.charAt(0) == '\uFEFF' ? quelle.substring(1) : quelle;
        if (q.trim().isEmpty()) {
            throw new IllegalArgumentException("Bitte zuerst Code eingeben.");
        }
        if (q.length() > MAX_QUELLE) {
            throw new IllegalArgumentException("Der Code ist zu lang (höchstens " + MAX_QUELLE + " Zeichen).");
        }
        Probelauf.Sprache sp;
        boolean erkannt = false;
        if (sprache.equals("asm")) {
            sp = Probelauf.Sprache.ASM;
        } else if (sprache.equals("c")) {
            sp = Probelauf.Sprache.C;
        } else if (sprache.isEmpty()) {
            sp = Probelauf.erkenneAmInhalt(q);
            erkannt = true;
        } else {
            throw new IllegalArgumentException("Unbekannte Sprache: " + sprache);
        }
        Probelauf.Bericht b = sp == Probelauf.Sprache.ASM
                ? Probelauf.assembler(q, Probelauf.MAX_SCHRITTE_ASM, schritte.equals("1") ? Probelauf.SCHRITTE_ANZEIGEN : 0,
                        streng.equals("1"))
                : Probelauf.c(q, Probelauf.MAX_SCHRITTE_C, MAX_TIEFE_WEB);
        return new Json().objekt().feld("ok", true).feld("sprache", sp == Probelauf.Sprache.ASM ? "asm" : "c")
                .feld("erkannt", erkannt).feld("fehler", b.fehler()).feld("text", b.text()).ende().toString();
    }

    // --- helpers

    // --- Automat ueben (AutomatJson, exercise.cpu.FsmTrainer)

    /** Instructions, building blocks and signals for "Automat üben" (see {@link AutomatJson#katalog()}). */
    @JSExport
    public static String fsmKatalog() {
        return mitFehlern(AutomatJson::katalog);
    }

    /**
     * One instruction, also custom ("eigen:rd,pc,mem"): {@code {"ok":true,"id","gruppe","syntax","format","wirkung"}}
     * or {@code {"ok":false,"fehler":"..."}}.
     */
    @JSExport
    public static String fsmBefehl(String id) {
        return mitFehlern(() -> AutomatJson.befehl(leer(id)));
    }

    /**
     * Checks the states for an instruction (see {@link AutomatJson#pruefen}).
     *
     * @param befehl  id from {@link #fsmKatalog()}, e.g. "lw" or "jalm", or custom ("eigen:rd,pc,mem")
     * @param eingabe states separated by line breaks, fields by tabs
     */
    @JSExport
    public static String fsmPruefen(String befehl, String eingabe) {
        return mitFehlern(() -> AutomatJson.pruefen(leer(befehl), eingabe));
    }

    /** IllegalArgumentException = message for students, anything else = internal error; both as {ok:false}. */
    private static String mitFehlern(java.util.function.Supplier<String> aufruf) {
        try {
            return aufruf.get();
        } catch (IllegalArgumentException e) {
            return fehler(e.getMessage());
        } catch (Throwable e) {
            return fehler("Interner Fehler: " + e);
        }
    }

    private static String leer(String s) {
        return s == null ? "" : s.trim();
    }

    private static String fehler(String text) {
        return new Json().objekt().feld("ok", false).feld("fehler", text == null ? "Unbekannter Fehler" : text).ende().toString();
    }

    /** Hex text (1-16 digits, unsigned) -&gt; long. By hand so it surely works in TeaVM. */
    static long hexZuLong(String s) {
        if (s.isEmpty() || s.length() > 16) {
            throw new IllegalArgumentException("Ungültiger Seed: " + s);
        }
        long v = 0;
        for (int i = 0; i < s.length(); i++) {
            int d = Character.digit(s.charAt(i), 16);
            if (d < 0) {
                throw new IllegalArgumentException("Ungültiger Seed: " + s);
            }
            v = (v << 4) | d;
        }
        return v;
    }

    /** long -&gt; 16 hex digits, like %016x. */
    static String hex16(long v) {
        String h = Long.toHexString(v);
        return "0".repeat(16 - h.length()) + h;
    }

    /** String as a JSON literal (see {@link Json#text}). */
    static String json(String s) {
        return Json.text(s);
    }
}
