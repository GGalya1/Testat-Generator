package de.ro.testat.web;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Exercises;
import de.ro.testat.exercise.cpu.FsmTrainer;
import de.ro.testat.latex.DocumentBuilder;
import de.ro.testat.probelauf.Probelauf;
import de.ro.testat.testat.Templates;
import de.ro.testat.testat.Testat;
import org.teavm.jso.JSExport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Schnittstelle fuer die Webseite. Wird mit TeaVM nach JavaScript uebersetzt (mvn -Pweb package)
 * und laeuft komplett im Browser - es gibt keinen Server, der rechnet.
 *
 * Nur Uebungsblaetter: Seeds kommen zufaellig von der Webseite. Schluessel, .werk-Dateien und
 * Zuordnungsdateien gibt es hier bewusst nicht, echte Testate entstehen weiter offline.
 *
 * Ueber die Grenze Java/JavaScript gehen nur Strings (Ein- und Ausgabe als JSON-Text), das ist mit
 * TeaVM am einfachsten und robust. Die Klasse laeuft auch normal auf der JVM (siehe WebApiTest).
 */
public final class WebApi {

    /** Hoechstens so viele Blaetter auf einmal. */
    public static final int MAX_BLAETTER = 20;

    /**
     * Rekursionsgrenze fuer C im Probelauf auf der Webseite. Im Browser gibt es keinen Thread mit
     * grossem Stack; der JavaScript-Stack reicht fuer etwa 800 Aufrufe (Kommandozeile: 2000).
     */
    public static final int MAX_TIEFE_WEB = 500;

    /** Laengster Quelltext fuer den Probelauf (Zeichen). */
    public static final int MAX_QUELLE = 50_000;

    /** Statische LaTeX-Dateien (praeambel.tex, ...), von der Webseite hereingereicht. */
    private static final Map<String, String> RESSOURCEN = new HashMap<>();

    private WebApi() {
    }

    /**
     * Alles, was die Webseite fuer die Auswahl braucht:
     * {@code {"vorlagen":[{"id","titel","aufgaben":[...]}], "typen":[{"id","hilfe"}], "ressourcen":[...]}}
     */
    @JSExport
    public static String katalog() {
        StringBuilder sb = new StringBuilder("{\"vorlagen\":[");
        boolean erstes = true;
        for (String id : Templates.all().keySet()) {
            Testat t = Templates.get(id).orElseThrow();
            sb.append(erstes ? "" : ",").append("{\"id\":").append(json(id))
                    .append(",\"titel\":").append(json(t.title())).append(",\"aufgaben\":[");
            List<Exercise> ex = t.exercises();
            for (int i = 0; i < ex.size(); i++) {
                sb.append(i > 0 ? "," : "").append(json(ex.get(i).describe()));
            }
            sb.append("]}");
            erstes = false;
        }
        sb.append("],\"typen\":[");
        erstes = true;
        for (Map.Entry<String, String> e : Exercises.help().entrySet()) {
            sb.append(erstes ? "" : ",").append("{\"id\":").append(json(e.getKey()))
                    .append(",\"hilfe\":").append(json(e.getValue())).append('}');
            erstes = false;
        }
        sb.append("],\"ressourcen\":[");
        List<String> res = DocumentBuilder.resourceNames();
        for (int i = 0; i < res.size(); i++) {
            sb.append(i > 0 ? "," : "").append(json(res.get(i)));
        }
        return sb.append("]}").toString();
    }

    /** Die Webseite laedt praeambel.tex usw. und gibt sie hier einmal herein. */
    @JSExport
    public static void setzeRessource(String name, String inhalt) {
        RESSOURCEN.put(name, inhalt);
    }

    /**
     * Erzeugt Uebungsblaetter.
     *
     * @param vorlage id einer Vorlage, oder leer, dann gilt {@code kette}
     * @param kette   eigene Aufgabenkette wie bei --aufgaben, z. B. "asm2bin:B,J bin2asm"
     * @param titel   Ueberschrift fuer eine eigene Kette (leer: "Uebung")
     * @param seeds   Seeds als Hex, durch Komma getrennt; ein Seed = ein Blatt
     * @return {@code {"ok":true,"name":...,"beschreibung":...,"blaetter":[{"name","seed","fragen":[...]}],
     *         "dateien":{"main.tex":...}}} oder {@code {"ok":false,"fehler":"..."}}
     */
    @JSExport
    public static String erzeugen(String vorlage, String kette, String titel, String seeds) {
        try {
            return erzeugenOderFehler(leer(vorlage), leer(kette), leer(titel), leer(seeds));
        } catch (IllegalArgumentException e) {
            return fehler(e.getMessage());
        } catch (Throwable e) {
            // z. B. IllegalStateException, wenn eine Loesung die Pruefung nicht besteht
            return fehler("Interner Fehler: " + e);
        }
    }

    /**
     * Wie {@link #erzeugen}, aber ohne Fehler abzufangen: eine Ausnahme kommt mit dem
     * JavaScript-Stack bei der Webseite an. Nur zur Fehlersuche (web/test/smoke.mjs).
     */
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
            name = "uebung_" + vorlage;
        } else {
            if (kette.isEmpty()) {
                throw new IllegalArgumentException("Bitte mindestens eine Aufgabe auswählen.");
            }
            testat = Testat.builder("eigen", titel.isEmpty() ? "Übung" : titel)
                    .addAll(Exercises.parseChain(kette))
                    .build();
            name = "uebung_eigen";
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
            throw new IllegalArgumentException("Höchstens " + MAX_BLAETTER + " Blätter auf einmal.");
        }

        List<DocumentBuilder.Entry> entries = new ArrayList<>();
        StringBuilder blaetter = new StringBuilder("[");
        for (int b = 0; b < seedListe.size(); b++) {
            long seed = seedListe.get(b);
            String blattName = "Uebung-" + (b + 1);
            List<Exercise.Part> parts = testat.generate(seed);
            entries.add(new DocumentBuilder.Entry(blattName, seed, parts));
            blaetter.append(b > 0 ? "," : "").append("{\"name\":").append(json(blattName))
                    .append(",\"seed\":").append(json(hex16(seed))).append(",\"fragen\":[");
            for (int i = 0; i < parts.size(); i++) {
                blaetter.append(i > 0 ? "," : "").append(json(parts.get(i).frage()));
            }
            blaetter.append("]}");
        }
        blaetter.append(']');

        Map<String, String> dateien = DocumentBuilder.build(testat, name, entries, r -> {
            String inhalt = RESSOURCEN.get(r);
            if (inhalt == null) {
                throw new IllegalStateException("Ressource fehlt: " + r + " (setzeRessource nicht aufgerufen)");
            }
            return inhalt;
        });

        StringBuilder sb = new StringBuilder("{\"ok\":true,\"name\":").append(json(name))
                .append(",\"titel\":").append(json(testat.title()))
                .append(",\"beschreibung\":").append(json(testat.describe()))
                .append(",\"blaetter\":").append(blaetter)
                .append(",\"dateien\":{");
        boolean erstes = true;
        for (Map.Entry<String, String> e : dateien.entrySet()) {
            sb.append(erstes ? "" : ",").append(json(e.getKey())).append(':').append(json(e.getValue()));
            erstes = false;
        }
        return sb.append("}}").toString();
    }

    // ------------------------------------------------------------------ Probelauf

    /**
     * Probelauf: fuehrt eigenen Code aus, wie {@code java -jar testat-generator-probelauf.jar},
     * ohne Bewertung.
     *
     * @param quelle   RISC-V-Assembler oder C
     * @param sprache  "asm", "c" oder leer (am Inhalt erkennen)
     * @param schritte "1" = bei Assembler jeden ausgefuehrten Befehl zeigen (wie --schritte)
     * @param streng   "1" = bei Assembler die Aufrufkonvention pruefen (wie --streng)
     * @return {@code {"ok":true,"sprache":"asm"|"c","erkannt":bool,"fehler":bool,"text":"..."}}
     *         (fehler = Syntax- oder Laufzeitfehler im Programm) oder {@code {"ok":false,"fehler":"..."}}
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

    /** Wie {@link #ausfuehren}, aber ohne Fehler abzufangen. Nur zur Fehlersuche (web/test/smoke.mjs). */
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
        return "{\"ok\":true,\"sprache\":" + json(sp == Probelauf.Sprache.ASM ? "asm" : "c")
                + ",\"erkannt\":" + erkannt + ",\"fehler\":" + b.fehler() + ",\"text\":" + json(b.text()) + "}";
    }

    // ------------------------------------------------------------------ Hilfen

    // ------------------------------------------------------------------ Automat ueben (FsmTrainer)

    /**
     * Fuer die Seite "Automat üben":
     * {@code {"felder":5,"vorschlaege":[...],"gegeben":[{"name","titel","signale":[...]}],
     * "befehle":[{"id","gruppe","syntax","format","wirkung","zustaende"}]}}
     */
    @JSExport
    public static String fsmKatalog() {
        try {
            StringBuilder sb = new StringBuilder("{\"ok\":true,\"felder\":").append(FsmTrainer.FELDER)
                    .append(",\"vorschlaege\":").append(jsonListe(FsmTrainer.vorschlaege()))
                    .append(",\"gegeben\":[{\"name\":\"S0\",\"titel\":\"Fetch\",\"signale\":")
                    .append(jsonListe(FsmTrainer.fetchSignale()))
                    .append("},{\"name\":\"S1\",\"titel\":\"Decode\",\"signale\":")
                    .append(jsonListe(FsmTrainer.decodeSignale())).append("}],\"befehle\":[");
            boolean erstes = true;
            for (FsmTrainer.Befehl b : FsmTrainer.befehle()) {
                sb.append(erstes ? "" : ",").append("{\"id\":").append(json(b.id()))
                        .append(",\"gruppe\":").append(json(b.gruppe()))
                        .append(",\"syntax\":").append(json(b.syntax()))
                        .append(",\"format\":").append(json(b.format()))
                        .append(",\"wirkung\":").append(json(b.wirkung()))
                        .append(",\"zustaende\":").append(b.zustaende()).append('}');
                erstes = false;
            }
            return sb.append("]}").toString();
        } catch (Throwable e) {
            return fehler("Interner Fehler: " + e);
        }
    }

    /**
     * Prueft die Zustaende fuer einen Befehl.
     *
     * @param befehl  id aus {@link #fsmKatalog()}, z. B. "lw" oder "jalm"
     * @param eingabe Zustaende durch Zeilenumbruch getrennt, die Felder eines Zustands durch Tabulator
     * @return {@code {"ok":true,"richtig":..,"eingabefehler":[{"zustand","feld","text"}],"ablauf":[[...]],
     *         "fehler":{"zustand","text","hinweise":[...]} oder null,"folge":[...]}} oder {@code {"ok":false,"fehler":"..."}}
     */
    @JSExport
    public static String fsmPruefen(String befehl, String eingabe) {
        try {
            FsmTrainer.Befehl b = FsmTrainer.befehl(leer(befehl)).orElse(null);
            if (b == null) {
                return fehler("Unbekannter Befehl: " + leer(befehl));
            }
            List<List<String>> felder = new ArrayList<>();
            for (String zustand : leer(eingabe).split("\n", -1)) {
                felder.add(List.of(zustand.split("\t", -1)));
            }
            FsmTrainer.Bewertung r = FsmTrainer.pruefen(b, felder);
            StringBuilder sb = new StringBuilder("{\"ok\":true,\"richtig\":").append(r.richtig()).append(",\"eingabefehler\":[");
            for (int i = 0; i < r.eingabefehler().size(); i++) {
                FsmTrainer.Eingabefehler f = r.eingabefehler().get(i);
                sb.append(i > 0 ? "," : "").append("{\"zustand\":").append(f.zustand()).append(",\"feld\":").append(f.feld())
                        .append(",\"text\":").append(json(f.text())).append('}');
            }
            sb.append("],\"ablauf\":[");
            for (int i = 0; i < r.ablauf().size(); i++) {
                sb.append(i > 0 ? "," : "").append(jsonListe(r.ablauf().get(i)));
            }
            sb.append("],\"fehler\":");
            if (r.fehler() == null) {
                sb.append("null");
            } else {
                sb.append("{\"zustand\":").append(r.fehler().zustand()).append(",\"text\":").append(json(r.fehler().text()))
                        .append(",\"hinweise\":").append(jsonListe(r.fehler().hinweise())).append('}');
            }
            return sb.append(",\"folge\":").append(jsonListe(r.folge())).append('}').toString();
        } catch (Throwable e) {
            return fehler("Interner Fehler: " + e);
        }
    }

    private static String jsonListe(List<String> liste) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < liste.size(); i++) {
            sb.append(i > 0 ? "," : "").append(json(liste.get(i)));
        }
        return sb.append(']').toString();
    }

    private static String leer(String s) {
        return s == null ? "" : s.trim();
    }

    private static String fehler(String text) {
        return "{\"ok\":false,\"fehler\":" + json(text == null ? "Unbekannter Fehler" : text) + "}";
    }

    /** Hex-Text (1-16 Stellen, ohne Vorzeichen) -> long. Von Hand, damit es sicher auch in TeaVM geht. */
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

    /** long -> 16 Hex-Stellen, wie %016x. */
    static String hex16(long v) {
        String h = Long.toHexString(v);
        return "0".repeat(16 - h.length()) + h;
    }

    /** String als JSON-Literal mit Anfuehrungszeichen. */
    static String json(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        String h = Integer.toHexString(c);
                        sb.append("\\u").append("0".repeat(4 - h.length())).append(h);
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
