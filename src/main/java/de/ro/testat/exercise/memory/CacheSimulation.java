package de.ro.testat.exercise.memory;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Selection;
import de.ro.testat.latex.Tex;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * "Cache-Zugriffe nachvollziehen": a read sequence on a small cache with hits, evictions and at least one
 * conflict (or capacity) miss. Half of the caches that are not fully associative get both kinds, so the
 * kind of a miss cannot be read off the organisation. Checked by a second, independent LRU simulation.
 *
 * <p>Sources: [HH21, ch. 8], [Hill87], [HS89]. See SOURCES.md.
 */
public final class CacheSimulation implements Exercise {

    /** Capacity and block size in words, ways. */
    record Config(int kapWorte, int blockWorte, int wege) {
        CacheModel cache() {
            return new CacheModel(4 * kapWorte, 4 * blockWorte, wege);
        }

        /**
         * Explicit because arrow labels depend on it: Java does not specify the record hashCode and TeaVM differs.
         * Same formula as the JDK (MemoryTest.konfigHashWieJdkRecord).
         *
         * <p>Sources: [JavaRecord]. See SOURCES.md.
         */
        @Override
        public int hashCode() {
            return (kapWorte * 31 + blockWorte) * 31 + wege;
        }
    }

    static final List<Config> DIREKT = List.of(new Config(8, 1, 1), new Config(8, 2, 1), new Config(16, 2, 1), new Config(16, 4, 1));
    static final List<Config> ASSOZIATIV = List.of(new Config(8, 1, 2), new Config(16, 1, 2), new Config(16, 2, 2),
            new Config(16, 1, 4), new Config(16, 2, 4));
    // at most 4 blocks: with 8 only one pattern fits into 12 accesses (9 compulsory, 1 capacity, 2 hits)
    static final List<Config> VOLL = List.of(new Config(4, 1, 4), new Config(8, 2, 4), new Config(16, 4, 4));
    /** For capacity and conflict misses in one sequence; 4 blocks for the same reason. */
    static final List<Config> MIXED_DIRECT = List.of(new Config(8, 2, 1), new Config(16, 4, 1));
    static final List<Config> MIXED_ASSOCIATIVE = List.of(new Config(8, 2, 2), new Config(16, 4, 2));

    private final String auswahl;

    public CacheSimulation() {
        this("zufall");
    }

    /** @param auswahl "direkt", "assoziativ", "voll" or "zufall" */
    public CacheSimulation(String auswahl) {
        this.auswahl = Selection.variante(auswahl, "cache-sim", "direkt", "assoziativ", "voll");
    }

    @Override
    public String id() {
        return "cache-sim";
    }

    @Override
    public List<String> preamble() {
        return List.of("\\usepackage{amsmath}", "\\usepackage{tikz}", "\\usetikzlibrary{arrows.meta}", "\\usetikzlibrary{positioning,shapes.geometric,calc}",
                "\\providecommand{\\zmark}[1]{\\tikz[remember picture,overlay]\\coordinate (#1);}");
    }

    @Override
    public String describe() {
        return id() + "(" + auswahl + ")";
    }

    @Override
    public Part generate(Random rng) {
        String art = auswahl.equals("zufall") ? List.of("direkt", "direkt", "assoziativ", "assoziativ", "voll").get(rng.nextInt(5)) : auswahl;
        boolean mixed = !art.equals("voll") && rng.nextBoolean();
        List<Config> pool = switch (art) {
            case "direkt" -> mixed ? MIXED_DIRECT : DIREKT;
            case "assoziativ" -> mixed ? MIXED_ASSOCIATIVE : ASSOZIATIV;
            default -> VOLL;
        };
        Config k = pool.get(rng.nextInt(pool.size()));
        List<Integer> folge = mixed ? mixedSequence(k, rng) : folge(k, rng);
        CacheModel c = k.cache();
        List<CacheModel.Access> z = new ArrayList<>();
        for (int a : folge) {
            z.add(c.lesen(a));
        }
        List<CacheModel.MissKind> arten = CacheModel.klassifiziere(k.cache(), folge);
        boolean[] kontrolle = lruUnabhaengig(k, folge);
        for (int i = 0; i < folge.size(); i++) {
            if (kontrolle[i] != z.get(i).hit()) {
                throw new IllegalStateException("Interner Fehler: Cache-Modell weicht ab bei Zugriff " + (i + 1));
            }
        }
        int misses = (int) z.stream().filter(x -> !x.hit()).count();

        StringBuilder a = new StringBuilder();
        a.append("Ein Cache hat ").append(c.beschreibung()).append(", Ersetzung LRU, und ist anfangs leer");
        if (c.wege > 1) {
            a.append("; ein neuer Block kommt in den freien Way mit der kleinsten Nummer");
        }
        a.append(". Adressen sind 32-Bit-Byteadressen. Ein Programm liest (\\texttt{lw}) nacheinander die Wörter an den "
                + "Adressen in der Tabelle.\n");
        a.append("\\begin{enumerate}[label=\\alph*)]\n");
        a.append("\\item Füllen Sie die Tabelle aus: Set, Tag (hexadezimal), Hit oder Miss und bei einem Miss dessen Art "
                + "(Compulsory, Capacity oder Conflict).\n");
        a.append(zugriffsTabelle(folge, null, null, c));
        a.append("\\item Geben Sie den Inhalt des Caches nach dem letzten Zugriff an (Tag je Set und Way).\n");
        a.append(inhaltTabelle(c, true));
        a.append("\\item Wie hoch ist die Miss-Rate dieser Zugriffsfolge?\n");
        a.append("\\end{enumerate}\n");

        StringBuilder l = new StringBuilder();
        l.append("Zerlegung: Byte-Offset 2~Bit, Block-Offset ").append(c.blockOffsetBits()).append("~Bit, Set ")
                .append(c.satzBits()).append("~Bit, Rest Tag. Damit Set $= (\\text{Adresse} / ").append(c.blockBytes)
                .append(") \\bmod ").append(c.saetze).append("$, Tag $= \\text{Adresse} / ").append(c.blockBytes * c.saetze).append("$.\n");
        l.append("Um die Tabelle auszufüllen, kann man diesen Ablauf auf jeden Zugriff anwenden:\n");
        l.append(ABLAUF);
        String praefix = "cs" + Integer.toHexString((folge.hashCode() * 31 + k.hashCode()) & 0x7FFFFFFF);
        List<Arrow> pfeile = abhaengigkeiten(k.cache(), folge, arten);
        l.append("\\begin{enumerate}[label=\\alph*)]\n");
        l.append("\\item Ausgefüllte Tabelle; die Pfeile rechts zeigen, woher ein Hit kommt bzw.\\ warum ein Block "
                + "nicht mehr im Cache war:\n").append(loesungsTabelle(folge, z, arten, pfeile, praefix)
                        .replace("\\end{tabular}\n", "\\end{tabular}%\n" + pfeilBild(pfeile, praefix)));
        l.append("{\\small \\textcolor{blue}{Blau}: Hit, der Block wurde zuletzt beim Zugriff am Pfeilanfang benutzt. "
                + "Andere Farben: Miss, obwohl der Block schon einmal im Cache war -- durchgezogen vom Zugriff, der ihn "
                + "verdrängt hat, gestrichelt vom letzten Zugriff auf ihn. Compulsory: erster Zugriff auf den Block. "
                + "Capacity: auch ein gleich großer vollassoziativer LRU-Cache hätte den Block nicht mehr. "
                + "Conflict: alle anderen Misses.\\par}\n");
        l.append("\\item Inhalt nach dem letzten Zugriff (Tag und Adressbereich des Blocks):\n").append(inhaltTabelle(c, false));
        l.append("\\item Miss-Rate ").append(MemTex.rate(misses, folge.size())).append(".\n");
        l.append("\\end{enumerate}\n");

        StringBuilder hm = new StringBuilder();
        for (int i = 0; i < z.size(); i++) {
            hm.append(switch (arten.get(i)) {
                case HIT -> 'H';
                case COMPULSORY -> 'C';
                case CAPACITY -> 'A';
                case CONFLICT -> 'K';
            });
        }
        String frage = c.organisation() + ", " + k.kapWorte() + " W, Block " + k.blockWorte() + " W: "
                + String.join(" ", folge.stream().map(Tex::hex).toList());
        String antwort = hm + " (H=Hit, C=Compulsory, A=Capacity, K=Conflict), Miss-Rate " + misses + "/" + folge.size();
        return new Part("Cache-Zugriffe nachvollziehen", a.toString(), l.toString(), frage, antwort);
    }

    /** Access sequence: some blocks in the same set (conflicts), some locality. */
    static List<Integer> folge(Config k, Random rng) {
        CacheModel muster = k.cache();
        for (int versuch = 0; versuch < 2000; versuch++) {
            int s0 = rng.nextInt(muster.saetze);
            List<Integer> bloecke = new ArrayList<>(); // block numbers
            int imSatz = muster.wege + 1 + (muster.saetze == 1 ? rng.nextInt(2) : rng.nextInt(2));
            // TreeSet: sorted order; HashSet order is a JDK detail that the browser does not share
            Set<Integer> tags = new TreeSet<>();
            while (tags.size() < imSatz) {
                tags.add(rng.nextInt(Math.max(8, imSatz + 4)));
            }
            for (int t : tags) {
                bloecke.add(t * muster.saetze + s0);
            }
            if (muster.saetze > 1) {
                int extra = 1 + rng.nextInt(2);
                for (int e = 0; e < extra; e++) {
                    int s = rng.nextInt(muster.saetze);
                    int b = rng.nextInt(8) * muster.saetze + s;
                    if (!bloecke.contains(b)) {
                        bloecke.add(b);
                    }
                }
            }
            int laenge = 10 + rng.nextInt(3);
            List<Integer> f = new ArrayList<>();
            int letzter = bloecke.get(0);
            for (int i = 0; i < laenge; i++) {
                int b = rng.nextInt(10) < 3 && i > 0 ? letzter : bloecke.get(rng.nextInt(bloecke.size()));
                int adr = b * muster.blockBytes + 4 * rng.nextInt(k.blockWorte());
                if (!f.isEmpty() && f.get(f.size() - 1) == adr) {
                    i--;
                    continue;
                }
                f.add(adr);
                letzter = b;
            }
            if (geeignet(k, f)) {
                return f;
            }
        }
        throw new IllegalStateException("Keine geeignete Zugriffsfolge gefunden für " + k);
    }

    /** Access sequence with at least one capacity and one conflict miss. */
    static List<Integer> mixedSequence(Config k, Random rng) {
        CacheModel model = k.cache();
        for (int attempt = 0; attempt < 5000; attempt++) {
            // one or two blocks more than fit into the cache, spread over all sets
            Set<Integer> blocks = new TreeSet<>();
            int count = model.bloecke() + 1 + rng.nextInt(2);
            while (blocks.size() < count) {
                blocks.add(rng.nextInt(4 * model.bloecke()));
            }
            List<Integer> pool = new ArrayList<>(blocks);
            int length = 10 + rng.nextInt(3);
            List<Integer> f = new ArrayList<>();
            while (f.size() < length) {
                int adr = pool.get(rng.nextInt(pool.size())) * model.blockBytes + 4 * rng.nextInt(k.blockWorte());
                if (f.isEmpty() || f.get(f.size() - 1) != adr) {
                    f.add(adr);
                }
            }
            if (geeignet(k, f) && CacheModel.klassifiziere(k.cache(), f).contains(CacheModel.MissKind.CAPACITY)) {
                return f;
            }
        }
        throw new IllegalStateException("Keine Zugriffsfolge mit Capacity- und Conflict-Miss gefunden für " + k);
    }

    private static boolean geeignet(Config k, List<Integer> f) {
        CacheModel c = k.cache();
        int hits = 0;
        int verdraengt = 0;
        for (int a : f) {
            CacheModel.Access z = c.lesen(a);
            hits += z.hit() ? 1 : 0;
            verdraengt += z.verdraengt() != null ? 1 : 0;
        }
        List<CacheModel.MissKind> arten = CacheModel.klassifiziere(k.cache(), f);
        long konflikt = arten.stream().filter(x -> x == CacheModel.MissKind.CONFLICT).count();
        long kapazitaet = arten.stream().filter(x -> x == CacheModel.MissKind.CAPACITY).count();
        boolean voll = c.saetze == 1;
        return hits >= 2 && f.size() - hits >= 4 && verdraengt >= 1 && (voll ? kapazitaet >= 1 : konflikt >= 1);
    }

    /**
     * Second LRU simulation, deliberately different: one list per set, most recent block last.
     *
     * <p>Sources: [Avizienis85]. See SOURCES.md.
     */
    static boolean[] lruUnabhaengig(Config k, List<Integer> folge) {
        int saetze = k.kapWorte() / k.blockWorte() / k.wege();
        List<LinkedList<Integer>> satz = new ArrayList<>();
        for (int s = 0; s < saetze; s++) {
            satz.add(new LinkedList<>());
        }
        boolean[] hit = new boolean[folge.size()];
        for (int i = 0; i < folge.size(); i++) {
            int block = folge.get(i) / (4 * k.blockWorte());
            LinkedList<Integer> l = satz.get(block % saetze);
            hit[i] = l.remove((Integer) block);
            l.addLast(block);
            if (l.size() > k.wege()) {
                l.removeFirst();
            }
        }
        return hit;
    }

    /** Arrow from access von to access nach (0-based). */
    record Arrow(int von, int nach, boolean gestrichelt, String farbe) {
    }

    private static final String[] FARBEN = {"red", "orange", "violet", "brown", "teal", "magenta", "olive", "cyan!60!black"};

    /**
     * Hit: arrow from the last access to the same block. Miss on a block loaded before: solid from the
     * evicting access, dashed from the last access to the block.
     */
    static List<Arrow> abhaengigkeiten(CacheModel c, List<Integer> folge, List<CacheModel.MissKind> arten) {
        Map<Integer, Integer> zuletzt = new HashMap<>();
        Map<Integer, Integer> verdraengtDurch = new HashMap<>();
        List<Arrow> out = new ArrayList<>();
        int farbe = 0;
        for (int i = 0; i < folge.size(); i++) {
            int a = folge.get(i);
            CacheModel.Access z = c.lesen(a);
            int block = c.blocknummer(a);
            if (z.hit()) {
                out.add(new Arrow(zuletzt.get(block), i, false, "blue"));
            } else if (arten.get(i) != CacheModel.MissKind.COMPULSORY) {
                String f = FARBEN[farbe++ % FARBEN.length];
                out.add(new Arrow(verdraengtDurch.get(block), i, false, f));
                out.add(new Arrow(zuletzt.get(block), i, true, f));
            }
            if (z.verdraengt() != null) {
                verdraengtDurch.put(z.verdraengt() * c.saetze + z.satz(), i);
            }
            zuletzt.put(block, i);
        }
        return out;
    }

    private static String loesungsTabelle(List<Integer> folge, List<CacheModel.Access> z, List<CacheModel.MissKind> arten,
                                          List<Arrow> pfeile, String praefix) {
        List<List<String>> zeilen = new ArrayList<>();
        for (int i = 0; i < folge.size(); i++) {
            CacheModel.Access x = z.get(i);
            final int nr = i;
            String art = arten.get(i).text();
            Arrow grund = pfeile.stream().filter(p -> p.nach() == nr && !p.gestrichelt() && !x.hit()).findFirst().orElse(null);
            if (grund != null) {
                art += ": verdrängt durch \\#" + (grund.von() + 1);
            }
            zeilen.add(List.of("\\#" + (i + 1), "\\texttt{" + Tex.hex(folge.get(i)) + "}", Integer.toString(x.satz()),
                    "\\texttt{" + Tex.hex(x.tag()) + "}", x.hit() ? "Hit" : "\\textbf{Miss}",
                    art + "\\hfill\\zmark{" + praefix + "-" + i + "}"));
        }
        return "\\renewcommand{\\arraystretch}{1.3}\n" + MemTex.tabelle("|r|c|c|c|c|p{4.9cm}|",
                List.of("Nr.", "Adresse", "Set", "Tag", "Hit/Miss", "Miss-Art"), zeilen, false)
                + "\\renewcommand{\\arraystretch}{1}\n";
    }

    /** Arrows to the right of the table, in lanes so that they do not overlap. */
    private static String pfeilBild(List<Arrow> pfeile, String praefix) {
        if (pfeile.isEmpty()) {
            return "";
        }
        List<Arrow> sortiert = new ArrayList<>(pfeile);
        sortiert.sort((p, q) -> Integer.compare(p.nach() - p.von(), q.nach() - q.von()));
        List<List<Arrow>> spuren = new ArrayList<>();
        Map<Arrow, Integer> spur = new HashMap<>();
        for (Arrow p : sortiert) {
            int s = 0;
            while (s < spuren.size() && spuren.get(s).stream().anyMatch(q -> !(q.nach() < p.von() || p.nach() < q.von()))) {
                s++;
            }
            if (s == spuren.size()) {
                spuren.add(new ArrayList<>());
            }
            spuren.get(s).add(p);
            spur.put(p, s);
        }
        double abstand = Math.min(0.32, 2.0 / spuren.size());
        StringBuilder sb = new StringBuilder("\\begin{tikzpicture}[remember picture, overlay, "
                + "pf/.style={-{Stealth[length=1.8mm]}, thick, rounded corners=3pt}]\n");
        for (Arrow p : pfeile) {
            double x = 0.3 + abstand * spur.get(p);
            String ende = p.gestrichelt() ? "0.9ex" : "1.6ex";
            sb.append(String.format(java.util.Locale.ROOT,
                    "\\draw[pf, %s%s] ([xshift=7pt,yshift=-0.3ex]%s-%d) -- ++(%.2f,0) |- ([xshift=7pt,yshift=%s]%s-%d);\n",
                    p.farbe(), p.gestrichelt() ? ", dashed" : "", praefix, p.von(), x, ende, praefix, p.nach()));
        }
        return sb.append("\\end{tikzpicture}%\n").toString();
    }

    /** Flow chart for classifying an access (hint in the model solution). */
    static final String ABLAUF = String.join("\n",
            "\\begin{center}",
            "\\begin{tikzpicture}[node distance=0.55cm and 1.1cm, font=\\small,",
            "    startstop/.style={draw, rectangle, rounded corners, minimum width=3cm, minimum height=0.8cm, align=center, fill=gray!10, thick},",
            "    decision/.style={draw, diamond, aspect=2.2, minimum width=3.2cm, align=center, fill=yellow!10, thick, inner sep=1pt},",
            "    process/.style={draw, rectangle, minimum width=2.9cm, minimum height=0.8cm, align=center, fill=blue!5, thick},",
            "    arrow/.style={-Stealth, thick, draw=black!70}]",
            "  \\node (start)  [startstop] {Zugriff: Set $S$, Tag $T$};",
            "  \\node (dec1)   [decision, below=of start] {Set $S$ enthält $T$?};",
            "  \\node (hit)    [process, right=of dec1] {Hit\\\\\\footnotesize(LRU aktualisieren)};",
            "  \\node (dec2)   [decision, below=of dec1] {Block schon\\\\einmal geladen?};",
            "  \\node (comp)   [process, left=of dec2] {Compulsory Miss};",
            "  \\node (dec3)   [decision, below=of dec2] {Vollassoziativer\\\\Cache: Hit?};",
            "  \\node (conf)   [process, left=of dec3] {Conflict Miss};",
            "  \\node (cap)    [process, right=of dec3] {Capacity Miss};",
            "  \\node (update) [process, below=of dec3] {Block in Set $S$ laden\\\\\\footnotesize(ersetzt den LRU-Block)};",
            "  \\node (end)    [startstop, below=of update] {nächster Zugriff};",
            "  \\draw [arrow] (start) -- (dec1);",
            "  \\draw [arrow] (dec1) -- node[anchor=south] {Ja} (hit);",
            "  \\draw [arrow] (dec1) -- node[anchor=east] {Nein} (dec2);",
            "  \\draw [arrow] (dec2) -- node[anchor=south] {Nein} (comp);",
            "  \\draw [arrow] (dec2) -- node[anchor=east] {Ja} (dec3);",
            "  \\draw [arrow] (dec3) -- node[anchor=south] {Ja} (conf);",
            "  \\draw [arrow] (dec3) -- node[anchor=south] {Nein} (cap);",
            "  \\draw [arrow] (comp.west) -- ++(-0.4,0) |- (update.west);",
            "  \\draw [arrow] (conf) |- (update.west);",
            "  \\draw [arrow] (cap) |- (update.east);",
            "  \\draw [arrow] (update) -- (end);",
            "  \\draw [arrow] let \\p1 = (hit.east), \\p2 = (cap.east) in (hit.east) -- ({max(\\x1,\\x2)+0.5cm},\\y1) |- (end.east);",
            "\\end{tikzpicture}",
            "\\end{center}",
            "Der Vergleich mit einem vollassoziativen Cache gleicher Größe (gleiche Zugriffe, LRU) trennt Capacity- von "
                    + "Conflict-Misses; bei einem vollassoziativen Cache selbst gibt es keine Conflict-Misses.\\par",
            "");

    private static String zugriffsTabelle(List<Integer> folge, List<CacheModel.Access> z, List<CacheModel.MissKind> arten, CacheModel c) {
        List<List<String>> zeilen = new ArrayList<>();
        for (int i = 0; i < folge.size(); i++) {
            if (z == null) {
                zeilen.add(List.of(Integer.toString(i + 1), "\\texttt{" + Tex.hex(folge.get(i)) + "}", "", "", "", ""));
            } else {
                CacheModel.Access x = z.get(i);
                zeilen.add(List.of(Integer.toString(i + 1), "\\texttt{" + Tex.hex(folge.get(i)) + "}",
                        Integer.toString(x.satz()), "\\texttt{" + Tex.hex(x.tag()) + "}", x.hit() ? "Hit" : "Miss",
                        arten.get(i).text() + (x.verdraengt() != null ? " (verdrängt Tag \\texttt{" + Tex.hex(x.verdraengt()) + "})" : "")));
            }
        }
        return MemTex.tabelle("|r|c|p{1.1cm}|p{1.3cm}|p{1.6cm}|p{5.2cm}|",
                List.of("Nr.", "Adresse", "Set", "Tag", "Hit/Miss", "Miss-Art"), zeilen, z == null);
    }

    private static String inhaltTabelle(CacheModel c, boolean leer) {
        StringBuilder spalten = new StringBuilder("|c|");
        List<String> kopf = new ArrayList<>();
        kopf.add("Set");
        int breite = c.wege > 4 ? 1 : c.wege > 2 ? 2 : 3;
        for (int w = 0; w < c.wege; w++) {
            spalten.append(c.wege > 4 ? "c|" : "p{" + breite + ".2cm}|");
            kopf.add("Way " + w);
        }
        List<List<String>> zeilen = new ArrayList<>();
        for (int s = 0; s < c.saetze; s++) {
            List<String> z = new ArrayList<>();
            z.add(Integer.toString(s));
            for (int w = 0; w < c.wege; w++) {
                Integer t = c.inhalt(s, w);
                if (leer) {
                    z.add("");
                } else if (t == null) {
                    z.add("leer");
                } else {
                    int start = c.blockAdresse(t, s);
                    String bereich = c.blockBytes == 4 ? Tex.hex(start)
                            : Tex.hex(start) + "--" + Tex.hex(start + c.blockBytes - 1);
                    z.add("\\texttt{" + Tex.hex(t) + "}" + (c.wege > 4 ? "" : " {\\footnotesize(" + bereich + ")}"));
                }
            }
            zeilen.add(z);
        }
        return MemTex.tabelle(spalten.toString(), kopf, zeilen, leer);
    }
}
